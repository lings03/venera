package com.lings.venera.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lings.venera.AppContainer
import com.lings.venera.data.ReadingPeriodTotal
import com.lings.venera.data.ReadingStatsRange
import com.lings.venera.data.ReadingStatsSummary
import com.lings.venera.data.summarizeReadingStats
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.reading_duration_hours
import com.lings.venera.generated.resources.reading_duration_hours_minutes
import com.lings.venera.generated.resources.reading_duration_minutes
import com.lings.venera.generated.resources.reading_duration_under_minute
import com.lings.venera.generated.resources.reading_statistics
import com.lings.venera.generated.resources.reading_stats_clear
import com.lings.venera.generated.resources.reading_stats_clear_message
import com.lings.venera.generated.resources.reading_stats_comics
import com.lings.venera.generated.resources.reading_stats_daily_average
import com.lings.venera.generated.resources.reading_stats_day_format
import com.lings.venera.generated.resources.reading_stats_empty
import com.lings.venera.generated.resources.reading_stats_less
import com.lings.venera.generated.resources.reading_stats_month
import com.lings.venera.generated.resources.reading_stats_month_year_format
import com.lings.venera.generated.resources.reading_stats_months
import com.lings.venera.generated.resources.reading_stats_more
import com.lings.venera.generated.resources.reading_stats_pause
import com.lings.venera.generated.resources.reading_stats_paused
import com.lings.venera.generated.resources.reading_stats_range_empty
import com.lings.venera.generated.resources.reading_stats_ranking
import com.lings.venera.generated.resources.reading_stats_resume
import com.lings.venera.generated.resources.reading_stats_streak
import com.lings.venera.generated.resources.reading_stats_total
import com.lings.venera.generated.resources.reading_stats_week
import com.lings.venera.generated.resources.reading_stats_weekdays
import com.lings.venera.generated.resources.reading_stats_year
import com.lings.venera.model.Comic
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.ComicGrid
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionHeader
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.vector
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Clock

@Composable
fun ReadingStatisticsPage(
    container: AppContainer,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
    initialRange: ReadingStatsRange = ReadingStatsRange.Week,
) {
    val entries by container.database.readingStats.entries
        .collectAsState(null)
    val settings by container.settingsStore.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var range by remember { mutableStateOf(initialRange) }
    var confirmClear by remember { mutableStateOf(false) }
    val today = remember { Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()) }
    val summary = remember(entries, range, today) { entries?.let { summarizeReadingStats(it, range, today) } }
    val gridState = rememberLazyGridState()
    val paused = settings.readingStatisticsPaused
    val pauseLabel = if (paused) Res.string.reading_stats_resume else Res.string.reading_stats_pause

    AppConfirmDialog(
        show = confirmClear,
        title = stringResource(Res.string.reading_stats_clear),
        message = stringResource(Res.string.reading_stats_clear_message),
        confirmText = stringResource(Res.string.clear),
        destructive = true,
        onDismissRequest = { confirmClear = false },
        onConfirm = {
            container.database.readingStats.clear(Clock.System.now().toEpochMilliseconds())
            confirmClear = false
        },
    )
    val ranges = ReadingStatsRange.entries
    PageScaffold(
        title = stringResource(Res.string.reading_statistics),
        onBack = onBack,
        isContentScrolled = gridState.canScrollBackward,
        actions = {
            AppTopBarActions(
                menuEntries =
                    listOf(
                        DropdownEntry(
                            items =
                                listOf(
                                    appMenuItem(
                                        text = stringResource(pauseLabel),
                                        icon = (if (paused) MiuixIcons.Symbol.Play else MiuixIcons.Symbol.Pause).vector,
                                        onClick = {
                                            scope.launch {
                                                container.settingsStore.update {
                                                    it.copy(readingStatisticsPaused = !paused)
                                                }
                                            }
                                        },
                                    ),
                                    appMenuItem(
                                        text = stringResource(Res.string.reading_stats_clear),
                                        icon = MiuixIcons.Symbol.Delete.vector,
                                        enabled = !entries.isNullOrEmpty(),
                                        destructive = true,
                                        onClick = { confirmClear = true },
                                    ),
                                ),
                        ),
                    ),
            )
        },
        bottomContent = {
            if (!entries.isNullOrEmpty()) {
                AppTabRow(
                    tabs = ranges.map { it.label() },
                    selectedTabIndex = ranges.indexOf(range),
                    onTabSelected = { range = ranges[it] },
                    modifier = Modifier.fillMaxWidth(),
                    edgePadding = GlassTopAppBarDefaults.HorizontalPadding,
                )
            }
        },
    ) { padding ->
        val current = summary
        when {
            current == null -> {
                Box(Modifier.fillMaxSize())
            }

            entries.isNullOrEmpty() -> {
                MessageState(
                    title = stringResource(Res.string.reading_stats_empty),
                    message = if (paused) stringResource(Res.string.reading_stats_paused) else "",
                    modifier = Modifier.padding(top = padding.calculateTopPadding()),
                )
            }

            else -> {
                val comics =
                    current.comics.map { item ->
                        Comic(
                            id = item.comicId,
                            sourceKey = item.sourceKey,
                            title = item.title,
                            cover = item.cover,
                            subtitle = readingDurationText(item.durationMs),
                        )
                    }
                ComicGrid(
                    state = gridState,
                    comics = comics,
                    onComicClick = openComic,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            end = 16.dp,
                            bottom =
                                (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                                    .coerceAtLeast(0.dp) + 16.dp,
                        ),
                    header = { ReadingStatsHeader(current, paused, hasComics = comics.isNotEmpty()) },
                    emptyTitle = stringResource(Res.string.reading_stats_range_empty),
                )
            }
        }
    }
}

@Composable
private fun ReadingStatsRange.label(): String =
    when (this) {
        ReadingStatsRange.Week -> stringResource(Res.string.reading_stats_week)
        ReadingStatsRange.Month -> stringResource(Res.string.reading_stats_month)
        ReadingStatsRange.Year -> stringResource(Res.string.reading_stats_year)
        ReadingStatsRange.All -> stringResource(Res.string.all)
    }

@Composable
private fun ReadingStatsHeader(
    summary: ReadingStatsSummary,
    paused: Boolean,
    hasComics: Boolean,
) {
    var selectedStart by remember(summary.range, summary.start) { mutableStateOf<LocalDate?>(null) }
    val selected =
        summary.periods.firstOrNull { it.start == selectedStart }
            ?: summary.periods.firstOrNull { it.isCurrent }
            ?: summary.periods.lastOrNull()
    Column(modifier = Modifier.fillMaxWidth()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                val wide = maxWidth >= 640.dp
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        ReadingStatsTotals(summary, paused, Modifier.width(240.dp).padding(top = 4.dp))
                        ReadingStatsChart(
                            summary = summary,
                            selected = selected,
                            onSelect = { selectedStart = it.start },
                            modifier = Modifier.weight(1F),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        ReadingStatsTotals(summary, paused, Modifier.fillMaxWidth())
                        ReadingStatsChart(
                            summary = summary,
                            selected = selected,
                            onSelect = { selectedStart = it.start },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        if (hasComics) {
            SectionHeader(
                title = stringResource(Res.string.reading_stats_ranking),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun ReadingStatsTotals(
    summary: ReadingStatsSummary,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text =
                listOfNotNull(
                    stringResource(Res.string.reading_stats_total),
                    stringResource(Res.string.reading_stats_paused).takeIf { paused },
                ).joinToString(" · "),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = emphasizedNumbers(readingDurationText(summary.totalMs, exact = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            ReadingStatValue(
                value = summary.streakDays.toString(),
                label = stringResource(Res.string.reading_stats_streak),
                modifier = Modifier.weight(1F),
            )
            ReadingStatValue(
                value = summary.comics.size.toString(),
                label = stringResource(Res.string.reading_stats_comics),
                modifier = Modifier.weight(1F),
            )
            ReadingStatValue(
                value = readingDurationText(summary.dailyAverageMs, exact = false),
                label = stringResource(Res.string.reading_stats_daily_average),
                modifier = Modifier.weight(1.2F),
            )
        }
    }
}

@Composable
private fun ReadingStatValue(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Numbers large, units at body size: `12 h 30 min` reads at a glance in any language. */
@Composable
private fun emphasizedNumbers(text: String) =
    buildAnnotatedString {
        val numberStyle = SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
        val unitStyle = SpanStyle(fontSize = 15.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Regex("""\d+|\D+""").findAll(text).forEach { match ->
            withStyle(if (match.value.first().isDigit()) numberStyle else unitStyle) { append(match.value) }
        }
    }

@Composable
private fun ReadingStatsChart(
    summary: ReadingStatsSummary,
    selected: ReadingPeriodTotal?,
    onSelect: (ReadingPeriodTotal) -> Unit,
    modifier: Modifier = Modifier,
) {
    val months = stringResource(Res.string.reading_stats_months).split(',')
    val weekdays = stringResource(Res.string.reading_stats_weekdays).split(',')
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selected != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        if (summary.range == ReadingStatsRange.All) {
                            stringResource(
                                Res.string.reading_stats_month_year_format,
                                selected.start.year.toString(),
                                months.monthName(selected.start),
                            )
                        } else {
                            stringResource(
                                Res.string.reading_stats_day_format,
                                months.monthName(selected.start),
                                selected.start.day.toString(),
                            )
                        },
                    modifier = Modifier.weight(1F),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
                Text(
                    text = readingDurationText(selected.durationMs, exact = false),
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        val colors = rememberReadingChartColors()
        when (summary.range) {
            ReadingStatsRange.Week -> {
                ReadingBarChart(
                    periods = summary.periods,
                    labels = weekdays,
                    selected = selected,
                    onSelect = onSelect,
                    colors = colors,
                )
            }

            ReadingStatsRange.All -> {
                ReadingBarChart(
                    periods = summary.periods,
                    labels = summary.periods.map { months.monthName(it.start) },
                    selected = selected,
                    onSelect = onSelect,
                    colors = colors,
                )
            }

            ReadingStatsRange.Month -> {
                ReadingMonthCalendar(summary.periods, weekdays, selected, onSelect, colors)
                ReadingHeatLegend(colors)
            }

            ReadingStatsRange.Year -> {
                ReadingYearHeatMap(summary.periods, months, selected, onSelect, colors)
                ReadingHeatLegend(colors)
            }
        }
    }
}

private fun List<String>.monthName(date: LocalDate): String = getOrNull(date.month.ordinal) ?: date.month.toString()

private class ReadingChartColors(
    val accent: Color,
    val onAccent: Color,
    val empty: Color,
    val future: Color,
    val text: Color,
    val secondaryText: Color,
    val selection: Color,
) {
    fun level(durationMs: Long): Color =
        when (heatLevel(durationMs)) {
            0 -> empty
            1 -> accent.copy(alpha = 0.28F)
            2 -> accent.copy(alpha = 0.5F)
            3 -> accent.copy(alpha = 0.75F)
            else -> accent
        }

    fun textOn(durationMs: Long): Color = if (heatLevel(durationMs) >= 3) onAccent else text
}

/** 0: nothing; then under 10 minutes, under 30, under an hour, an hour or more. */
internal fun heatLevel(durationMs: Long): Int {
    val minutes = durationMs / 60_000.0
    return when {
        durationMs <= 0L -> 0
        minutes < 10 -> 1
        minutes < 30 -> 2
        minutes < 60 -> 3
        else -> 4
    }
}

@Composable
private fun rememberReadingChartColors(): ReadingChartColors {
    val scheme = MiuixTheme.colorScheme
    return remember(scheme.primary, scheme.onPrimary, scheme.onSurface, scheme.onSurfaceVariantSummary) {
        ReadingChartColors(
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            empty = scheme.onSurface.copy(alpha = 0.07F),
            future = scheme.onSurface.copy(alpha = 0.03F),
            text = scheme.onSurface,
            secondaryText = scheme.onSurfaceVariantSummary,
            selection = scheme.onSurface,
        )
    }
}

@Composable
private fun ReadingBarChart(
    periods: List<ReadingPeriodTotal>,
    labels: List<String>,
    selected: ReadingPeriodTotal?,
    onSelect: (ReadingPeriodTotal) -> Unit,
    colors: ReadingChartColors,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MiuixTheme.textStyles.footnote2
    val maxDuration = periods.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
    val latestPeriods by rememberUpdatedState(periods)
    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(148.dp)
                .semantics { contentDescription = labels.joinToString() }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val items = latestPeriods
                        if (items.isEmpty()) return@detectTapGestures
                        val index = (offset.x / (size.width / items.size)).toInt().coerceIn(items.indices)
                        items[index].takeUnless { it.isFuture }?.let(onSelect)
                    }
                },
    ) {
        if (periods.isEmpty()) return@Canvas
        val slot = size.width / periods.size
        val labelHeight = 18.dp.toPx()
        val plotTop = 4.dp.toPx()
        val plotBottom = size.height - labelHeight - 6.dp.toPx()
        val barWidth = minOf(slot * 0.56F, 28.dp.toPx())
        val radius = CornerRadius(minOf(barWidth / 2, 6.dp.toPx()))
        val stub = 4.dp.toPx()
        val widestLabel =
            labels.maxOfOrNull { measurer.measure(it, labelStyle, maxLines = 1).size.width } ?: 0
        val labelStep = if (widestLabel + 4.dp.toPx() > slot) 2 else 1
        periods.forEachIndexed { index, period ->
            val centerX = slot * index + slot / 2
            val height =
                if (period.durationMs > 0) {
                    maxOf(stub, (plotBottom - plotTop) * period.durationMs / maxDuration)
                } else {
                    stub
                }
            val isSelected = period.start == selected?.start
            val color =
                when {
                    period.isFuture -> colors.future
                    period.durationMs <= 0L -> colors.empty
                    isSelected -> colors.accent
                    else -> colors.accent.copy(alpha = 0.4F)
                }
            drawRoundRect(
                color = color,
                topLeft = Offset(centerX - barWidth / 2, plotBottom - height),
                size = Size(barWidth, height),
                cornerRadius = radius,
            )
            val showLabel = (periods.lastIndex - index) % labelStep == 0
            labels.getOrNull(index)?.takeIf { showLabel }?.let { label ->
                val style =
                    labelStyle.copy(
                        color = if (isSelected) colors.text else colors.secondaryText,
                        fontWeight = if (period.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    )
                val layout = measurer.measure(label, style, maxLines = 1)
                drawText(
                    layout,
                    topLeft =
                        Offset(
                            (centerX - layout.size.width / 2F).coerceIn(0F, size.width - layout.size.width),
                            size.height - layout.size.height,
                        ),
                )
            }
        }
    }
}

@Composable
private fun ReadingMonthCalendar(
    days: List<ReadingPeriodTotal>,
    weekdays: List<String>,
    selected: ReadingPeriodTotal?,
    onSelect: (ReadingPeriodTotal) -> Unit,
    colors: ReadingChartColors,
) {
    if (days.isEmpty()) return
    val leading =
        days
            .first()
            .start.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal
    val rows = (leading + days.size + 6) / 7
    val measurer = rememberTextMeasurer()
    val headerStyle = MiuixTheme.textStyles.footnote2.copy(color = colors.secondaryText)
    val dayStyle = MiuixTheme.textStyles.footnote1
    val latestDays by rememberUpdatedState(days)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val gap = 6.dp
        val cell = minOf((maxWidth - gap * 6) / 7, 44.dp)
        val gridWidth = cell * 7 + gap * 6
        val headerHeight = 20.dp
        val height = headerHeight + gap + cell * rows + gap * (rows - 1)
        Canvas(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .width(gridWidth)
                    .height(height)
                    .pointerInput(cell, leading) {
                        detectTapGestures { offset ->
                            val step = (cell + gap).toPx()
                            val top = (headerHeight + gap).toPx()
                            if (offset.y < top) return@detectTapGestures
                            val column = (offset.x / step).toInt().coerceIn(0, 6)
                            val row = ((offset.y - top) / step).toInt()
                            latestDays.getOrNull(row * 7 + column - leading)?.takeUnless { it.isFuture }?.let(onSelect)
                        }
                    },
        ) {
            val cellPx = cell.toPx()
            val step = cellPx + gap.toPx()
            weekdays.take(7).forEachIndexed { column, label ->
                val layout = measurer.measure(label, headerStyle, maxLines = 1)
                drawText(
                    layout,
                    topLeft = Offset(column * step + (cellPx - layout.size.width) / 2, 0F),
                )
            }
            val top = (headerHeight + gap).toPx()
            days.forEachIndexed { index, day ->
                val position = index + leading
                val topLeft = Offset((position % 7) * step, top + (position / 7) * step)
                drawHeatCell(day, topLeft, cellPx, cellPx * 0.3F, colors, day.start == selected?.start)
                val style =
                    dayStyle.copy(
                        color =
                            if (day.isFuture) {
                                colors.secondaryText.copy(
                                    alpha = 0.5F,
                                )
                            } else {
                                colors.textOn(day.durationMs)
                            },
                        fontWeight = if (day.isCurrent) FontWeight.Bold else FontWeight.Normal,
                    )
                val layout = measurer.measure(day.start.day.toString(), style, maxLines = 1)
                drawText(
                    layout,
                    topLeft =
                        topLeft +
                            Offset((cellPx - layout.size.width) / 2, (cellPx - layout.size.height) / 2),
                )
            }
        }
    }
}

@Composable
private fun ReadingYearHeatMap(
    days: List<ReadingPeriodTotal>,
    months: List<String>,
    selected: ReadingPeriodTotal?,
    onSelect: (ReadingPeriodTotal) -> Unit,
    colors: ReadingChartColors,
) {
    if (days.isEmpty()) return
    val byMonth = remember(days) { days.groupBy { it.start.month.ordinal } }
    val measurer = rememberTextMeasurer()
    val labelStyle = MiuixTheme.textStyles.footnote2
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns =
            when {
                maxWidth < 420.dp -> 3
                maxWidth < 600.dp -> 4
                else -> 6
            }
        val blockGap = if (columns >= 6) 16.dp else 12.dp
        val blockWidth = (maxWidth - blockGap * (columns - 1)) / columns
        val gap = 2.dp
        val cell = (blockWidth - gap * 6) / 7
        val labelHeight = 16.dp
        val blockHeight = labelHeight + 4.dp + cell * 6 + gap * 5
        val blockRows = (12 + columns - 1) / columns
        val height = blockHeight * blockRows + blockGap * (blockRows - 1)
        val latestByMonth by rememberUpdatedState(byMonth)
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(height)
                    .pointerInput(columns, cell) {
                        detectTapGestures { offset ->
                            val blockStepX = (blockWidth + blockGap).toPx()
                            val blockStepY = (blockHeight + blockGap).toPx()
                            val month = (offset.y / blockStepY).toInt() * columns + (offset.x / blockStepX).toInt()
                            val monthDays = latestByMonth[month] ?: return@detectTapGestures
                            val localX = offset.x - (month % columns) * blockStepX
                            val localY = offset.y - (month / columns) * blockStepY - (labelHeight + 4.dp).toPx()
                            if (localY < 0) return@detectTapGestures
                            val step = (cell + gap).toPx()
                            val leading =
                                monthDays
                                    .first()
                                    .start.dayOfWeek.ordinal
                            val index = (localY / step).toInt() * 7 + (localX / step).toInt().coerceIn(0, 6) - leading
                            monthDays.getOrNull(index)?.takeUnless { it.isFuture }?.let(onSelect)
                        }
                    },
        ) {
            val cellPx = cell.toPx()
            val step = cellPx + gap.toPx()
            for (month in 0 until 12) {
                val monthDays = byMonth[month] ?: continue
                val origin =
                    Offset(
                        (month % columns) * (blockWidth + blockGap).toPx(),
                        (month / columns) * (blockHeight + blockGap).toPx(),
                    )
                val current = monthDays.any { it.isCurrent }
                val label =
                    measurer.measure(
                        months.getOrElse(month) { (month + 1).toString() },
                        labelStyle.copy(
                            color = if (current) colors.text else colors.secondaryText,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        maxLines = 1,
                    )
                drawText(label, topLeft = origin)
                val top = origin.y + (labelHeight + 4.dp).toPx()
                val leading =
                    monthDays
                        .first()
                        .start.dayOfWeek.ordinal
                monthDays.forEachIndexed { index, day ->
                    val position = index + leading
                    drawHeatCell(
                        day = day,
                        topLeft = Offset(origin.x + (position % 7) * step, top + (position / 7) * step),
                        size = cellPx,
                        radius = cellPx * 0.28F,
                        colors = colors,
                        selected = day.start == selected?.start,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawHeatCell(
    day: ReadingPeriodTotal,
    topLeft: Offset,
    size: Float,
    radius: Float,
    colors: ReadingChartColors,
    selected: Boolean,
) {
    drawRoundRect(
        color = if (day.isFuture) colors.future else colors.level(day.durationMs),
        topLeft = topLeft,
        size = Size(size, size),
        cornerRadius = CornerRadius(radius),
    )
    if (selected || day.isCurrent) {
        val stroke = (if (selected) 1.5F else 1F) * density
        val inset = -stroke / 2 - if (selected) density else 0F
        drawRoundRect(
            color = if (selected) colors.selection else colors.accent,
            topLeft = topLeft + Offset(inset, inset),
            size = Size(size - inset * 2, size - inset * 2),
            cornerRadius = CornerRadius(radius - inset),
            style = Stroke(width = stroke),
        )
    }
}

@Composable
private fun ReadingHeatLegend(colors: ReadingChartColors) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MiuixTheme.textStyles.footnote2
        Text(stringResource(Res.string.reading_stats_less), style = style, color = colors.secondaryText)
        Spacer(Modifier.width(2.dp))
        listOf(0L, 5L, 20L, 45L, 90L).forEach { minutes ->
            Box(
                modifier =
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.level(minutes * 60_000L)),
            )
        }
        Spacer(Modifier.width(2.dp))
        Text(stringResource(Res.string.reading_stats_more), style = style, color = colors.secondaryText)
    }
}

/**
 * A reading duration such as `2 h 15 min`. With [exact] false, time under a minute rounds to
 * `0 min` instead of `Under 1 min`, for totals and averages.
 */
@Composable
internal fun readingDurationText(
    durationMs: Long,
    exact: Boolean = true,
): String {
    val minutes = durationMs / 60_000L
    return when {
        exact && durationMs in 1 until 60_000L -> {
            stringResource(Res.string.reading_duration_under_minute)
        }

        minutes < 60 -> {
            stringResource(Res.string.reading_duration_minutes, minutes.toString())
        }

        minutes % 60 == 0L -> {
            stringResource(Res.string.reading_duration_hours, (minutes / 60).toString())
        }

        else -> {
            stringResource(
                Res.string.reading_duration_hours_minutes,
                (minutes / 60).toString(),
                (minutes % 60).toString(),
            )
        }
    }
}
