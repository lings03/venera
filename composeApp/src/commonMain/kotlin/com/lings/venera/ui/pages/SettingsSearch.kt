package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.no_matching_settings
import com.lings.venera.generated.resources.search_settings
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.AppSettings
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.vector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun rememberSettingsIndex(
    settings: AppSettings,
    platform: PlatformServices,
): List<SettingResult>? {
    val locale = LocalResourceLocale.current
    val index by produceState<List<SettingResult>?>(null, locale, settings, platform) {
        value =
            withContext(Dispatchers.Default) {
                settingsIndex(settings, platform.platform, platform.supportsDynamicColors, platform.supportsBlurEffects)
            }
    }
    return index
}

@Composable
internal fun SettingsSearchField(
    query: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AppSearchField(
            query = query,
            onQueryChange = onChange,
            onSearch = { onSubmit() },
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier =
                Modifier
                    .widthIn(max = SettingsColumnWidth)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            expanded = false
                            onChange("")
                            focus.clearFocus()
                            true
                        } else {
                            false
                        }
                    },
            label = stringResource(Res.string.search_settings),
        )
    }
}

@Composable
internal fun SettingsSearchResults(
    matches: List<SettingResult>?,
    terms: List<String>,
    state: LazyListState,
    padding: PaddingValues,
    onOpen: (SettingResult) -> Unit,
) {
    if (matches == null) return
    if (matches.isEmpty()) {
        MessageState(
            title = stringResource(Res.string.no_matching_settings),
            modifier = Modifier.fillMaxSize().padding(padding),
        )
        return
    }
    val colors = MiuixTheme.colorScheme
    val emphasis = SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = state,
        contentPadding =
            PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = maxOf(padding.calculateBottomPadding(), LocalRootNavigationBottomPadding.current) + 16.dp,
            ),
    ) {
        itemsIndexed(matches) { index, result ->
            val top = if (index == 0) 20.dp else 0.dp
            val bottom = if (index == matches.lastIndex) 20.dp else 0.dp
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(top, top, bottom, bottom))
                        .background(colors.surfaceContainer)
                        .clickable(role = Role.Button) { onOpen(result) }
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1F), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val highlighted =
                        remember(result, terms, emphasis) {
                            buildAnnotatedString {
                                append(result.title)
                                terms.forEach { term ->
                                    val start = result.title.indexOf(term, ignoreCase = true)
                                    if (start >= 0) addStyle(emphasis, start, start + term.length)
                                }
                            }
                        }
                    BasicText(
                        text = highlighted,
                        style = MiuixTheme.textStyles.body1.copy(color = colors.onSurfaceContainer),
                    )
                    Text(
                        text = result.path,
                        style = MiuixTheme.textStyles.footnote1,
                        color = colors.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = MiuixIcons.Symbol.ChevronForward.vector,
                    contentDescription = null,
                    tint = colors.onSurfaceVariantSummary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

internal val SettingsColumnWidth = 840.dp
