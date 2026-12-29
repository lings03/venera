package com.lings.venera.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.continue_reading
import com.lings.venera.generated.resources.done
import com.lings.venera.generated.resources.edit_home
import com.lings.venera.generated.resources.history
import com.lings.venera.generated.resources.home_covers
import com.lings.venera.generated.resources.home_hide
import com.lings.venera.generated.resources.home_text_only
import com.lings.venera.generated.resources.local_comics
import com.lings.venera.generated.resources.read_later
import com.lings.venera.generated.resources.restore_defaults
import com.lings.venera.settings.HomeMode
import com.lings.venera.settings.HomeSection
import com.lings.venera.settings.homeMode
import com.lings.venera.ui.components.AppBottomSheet
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.AppTabStyle
import com.lings.venera.ui.components.ComicShelf
import com.lings.venera.ui.components.ComicShelfEntry
import com.lings.venera.ui.components.SectionHeader
import com.lings.venera.ui.components.horizontalWheelScroll
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val HomeSection.label: StringResource
    get() =
        when (this) {
            HomeSection.Continue -> Res.string.continue_reading
            HomeSection.History -> Res.string.history
            HomeSection.ReadLater -> Res.string.read_later
            HomeSection.Local -> Res.string.local_comics
        }

private val HomeMode.label: StringResource
    get() =
        when (this) {
            HomeMode.Covers -> Res.string.home_covers
            HomeMode.TextOnly -> Res.string.home_text_only
            HomeMode.Hidden -> Res.string.home_hide
        }

@Composable
internal fun HomeSectionsSheet(
    show: Boolean,
    modes: Map<String, String>,
    saving: Boolean,
    onEdit: (HomeSection, HomeMode) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppBottomSheet(
        show = show,
        title = stringResource(Res.string.edit_home),
        dismissText = stringResource(Res.string.cancel),
        onDismissRequest = onDismiss,
        dismissEnabled = !saving,
        confirmText = stringResource(Res.string.done),
        confirmEnabled = !saving,
        onConfirm = onConfirm,
        enableWindowDim = false,
    ) {
        val labels = HomeMode.entries.map { stringResource(it.label) }
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HomeSection.entries.forEach { section ->
                val title = stringResource(section.label)
                val options: @Composable () -> Unit = {
                    AppTabRow(
                        tabs = labels,
                        selectedTabIndex = modes.homeMode(section).ordinal,
                        onTabSelected = { index -> if (!saving) onEdit(section, HomeMode.entries[index]) },
                        style = AppTabStyle.Segmented,
                        minWidth = 64.dp,
                    )
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val scale = LocalDensity.current.fontScale.coerceAtLeast(1F)
                    if (maxWidth < 254.dp * scale) {
                        AppDropdownPreference(
                            title = title,
                            items = labels,
                            selectedIndex = modes.homeMode(section).ordinal,
                            onSelectedIndexChange = { onEdit(section, HomeMode.entries[it]) },
                            enabled = !saving,
                        )
                    } else if (maxWidth >= 424.dp * scale) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, modifier = Modifier.weight(1F), style = MiuixTheme.textStyles.body1)
                            Column(Modifier.width(264.dp * scale)) { options() }
                        }
                    } else {
                        Column {
                            Text(title, style = MiuixTheme.textStyles.body1, modifier = Modifier.padding(start = 4.dp))
                            options()
                        }
                    }
                }
            }
            AppInlineAction(
                text = stringResource(Res.string.restore_defaults),
                onClick = onReset,
                enabled = !saving && HomeSection.entries.any { modes.homeMode(it) != HomeMode.Covers },
                modifier = Modifier.align(Alignment.CenterHorizontally),
                filled = false,
            )
        }
    }
}

@Composable
internal fun HomeShelf(
    mode: HomeMode,
    title: String,
    entries: List<ComicShelfEntry>,
    scale: Double,
    onSeeAll: () -> Unit,
) {
    if (mode == HomeMode.Hidden || entries.isEmpty()) return
    if (mode == HomeMode.Covers) {
        ComicShelf(title = title, entries = entries, scale = scale, onSeeAll = onSeeAll)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(title, modifier = Modifier.padding(horizontal = 16.dp), onClick = onSeeAll)
        val state = rememberLazyListState()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = textShelfColumns(maxWidth, LocalDensity.current.fontScale, entries.size)
            val pages = remember(entries, columns) { entries.chunked(columns * 3) }
            val width = (maxWidth - if (pages.size > 1) 52.dp else 32.dp).coerceAtLeast(1.dp)
            LazyRow(
                state = state,
                modifier = Modifier.fillMaxWidth().horizontalWheelScroll(state),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                items(pages.size) { page ->
                    Card(modifier = Modifier.width(width), insideMargin = PaddingValues(vertical = 4.dp)) {
                        pages[page].chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth()) {
                                row.forEach { entry -> TextShelfEntry(entry, Modifier.weight(1F)) }
                                if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
                            }
                        }
                    }
                }
            }
        }
    }
}

// A single card keeps the text rows aligned. Leave a glimpse of the next
// page only when there are more than three rows of books to browse.
internal fun textShelfColumns(width: Dp, fontScale: Float, count: Int): Int {
    val maxColumns = ((width - 32.dp) / (316.dp * fontScale.coerceAtLeast(1F))).toInt().coerceIn(1, 3)
    val items = count.coerceIn(1, maxColumns * 3)
    val rows = (items + maxColumns - 1) / maxColumns
    return (items + rows - 1) / rows
}

@Composable
private fun TextShelfEntry(entry: ComicShelfEntry, modifier: Modifier) {
    Row(
        modifier =
            modifier
                .clickable(role = Role.Button, onClick = entry.onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1F), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.comic.title,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.comic.subtitle.isNotBlank()) {
                Text(
                    text = entry.comic.subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        entry.caption?.let { caption ->
            Text(
                text = caption,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
