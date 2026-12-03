package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.account
import com.lings.venera.generated.resources.log_out
import com.lings.venera.generated.resources.log_out_from_this_comic_source_account
import com.lings.venera.generated.resources.logged_in
import com.lings.venera.generated.resources.login
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.source_account_actions
import com.lings.venera.generated.resources.source_account_hint
import com.lings.venera.i18n.sourceTr
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.SourceAccountInfoItem
import com.lings.venera.source.ComicSourceService
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMenuButton
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.vector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun sourceMatchesQuery(query: String, name: String, key: String, description: String?): Boolean =
    query.trim().split(Regex("\\s+")).all { term ->
        listOfNotNull(name, key, description).any { it.contains(term, ignoreCase = true) }
    }

/** Keep source labels readable when actions would consume most of a narrow row. */
@Composable
internal fun SourceActionLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val stacked = maxWidth < 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        if (stacked) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) { content() }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

@Composable
internal fun SourceMonogram(name: String) {
    Box(
        modifier =
            Modifier
                .padding(end = 8.dp)
                .size(44.dp)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1).uppercase(), style = MiuixTheme.textStyles.title4, color = MiuixTheme.colorScheme.primary)
    }
}

@Composable
internal fun SourceStatusLabel(text: String, highlighted: Boolean = false) {
    Text(
        text = text,
        modifier =
            Modifier
                .background(
                    if (highlighted) {
                        MiuixTheme.colorScheme.primary.copy(alpha = 0.08f)
                    } else {
                        MiuixTheme.colorScheme.surface
                    },
                    RoundedCornerShape(8.dp),
                ).padding(horizontal = 8.dp, vertical = 4.dp),
        style = MiuixTheme.textStyles.footnote1,
        color = if (highlighted) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Stable
internal class SourceAccountState(
    private val service: ComicSourceService,
    private val sourceKey: String,
    private val scope: CoroutineScope,
) {
    var loggedIn by mutableStateOf(service.isLoggedIn(sourceKey))
        private set
    var items by mutableStateOf<List<SourceAccountInfoItem>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var confirmLogout by mutableStateOf(false)

    private fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                AppLogger.warning("SourceAccount", "Account operation failed", throwable)
                error = throwable.message ?: getString(Res.string.operation_failed)
            } finally {
                busy = false
            }
        }
    }

    private suspend fun loadItems() {
        loggedIn = service.isLoggedIn(sourceKey)
        if (!loggedIn) {
            items = emptyList()
            return
        }
        when (val result = service.accountInfoItems(sourceKey)) {
            is AppResult.Success -> items = result.value
            is AppResult.Failure -> error = result.message
        }
    }

    fun refresh() = run { loadItems() }

    fun invoke(item: SourceAccountInfoItem) =
        run {
            when (val result = service.invokeAccountInfoItem(sourceKey, item.index)) {
                is AppResult.Success -> loadItems()
                is AppResult.Failure -> error = result.message
            }
        }

    fun logout() {
        confirmLogout = false
        run {
            when (val result = service.logout(sourceKey)) {
                is AppResult.Success -> loadItems()
                is AppResult.Failure -> error = result.message
            }
        }
    }
}

@Composable
internal fun rememberSourceAccountState(container: AppContainer, source: ComicSourceInfo?): SourceAccountState {
    val scope = rememberCoroutineScope()
    val state =
        remember(container, source?.key) {
            SourceAccountState(container.sourceService, source?.key.orEmpty(), scope)
        }
    val visible = LocalNavigationPageVisible.current
    LaunchedEffect(state, visible, source?.hasAccount) {
        if (visible && source?.hasAccount == true) state.refresh()
    }
    AppConfirmDialog(
        show = state.confirmLogout,
        title = stringResource(Res.string.log_out),
        message = stringResource(Res.string.log_out_from_this_comic_source_account),
        destructive = true,
        onDismissRequest = { state.confirmLogout = false },
        onConfirm = state::logout,
    )
    return state
}

@Composable
internal fun SourceAccountCard(source: ComicSourceInfo, state: SourceAccountState, onLogin: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        SourceAccountRows(source, state, onLogin)
    }
}

@Composable
internal fun SourceAccountRows(source: ComicSourceInfo, state: SourceAccountState, onLogin: () -> Unit) {
    BasicComponent(
        title = stringResource(Res.string.account),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        summary = if (state.loggedIn) null else stringResource(Res.string.source_account_hint),
        enabled = !state.busy,
        onClick = if (state.loggedIn) null else onLogin,
        endActions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.busy) {
                    InfiniteProgressIndicator(size = 22.dp)
                } else if (state.loggedIn) {
                    SourceStatusLabel(stringResource(Res.string.logged_in), highlighted = true)
                    AppMenuButton(
                        entries =
                            listOf(
                                DropdownEntry(
                                    items =
                                        listOf(
                                            appMenuItem(
                                                text = stringResource(Res.string.log_out),
                                                icon = MiuixIcons.Symbol.ContactsCircle.vector,
                                                destructive = true,
                                                onClick = { state.confirmLogout = true },
                                            ),
                                        ),
                                ),
                            ),
                    ) {
                        Icon(MiuixIcons.Symbol.More.vector, stringResource(Res.string.source_account_actions))
                    }
                } else {
                    Text(
                        stringResource(Res.string.login),
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Icon(MiuixIcons.Symbol.ChevronForward.vector, null, modifier = Modifier.size(18.dp))
                }
            }
        },
    )
    if (state.loggedIn) {
        state.items.forEach { item ->
            BasicComponent(
                enabled = !state.busy,
                onClick = if (item.hasAction) ({ state.invoke(item) }) else null,
                endActions =
                    if (item.hasAction) {
                        { Icon(MiuixIcons.Symbol.ChevronForward.vector, null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(sourceTr(item.title, source), modifier = Modifier.padding(end = 16.dp))
                    item.data?.let { data ->
                        Text(data, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }
        }
    }
    state.error?.let { error ->
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(error, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.error)
            AppInlineAction(
                text = stringResource(Res.string.retry),
                tone = AppActionTone.Primary,
                enabled = !state.busy,
                onClick = state::refresh,
            )
        }
    }
}
