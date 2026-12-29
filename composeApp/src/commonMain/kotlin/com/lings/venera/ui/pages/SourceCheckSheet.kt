package com.lings.venera.ui.pages

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.data.RepositorySourceImageProbe
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.close
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy
import com.lings.venera.generated.resources.source_check
import com.lings.venera.generated.resources.source_check_all
import com.lings.venera.generated.resources.source_check_catalog
import com.lings.venera.generated.resources.source_check_chapters
import com.lings.venera.generated.resources.source_check_comic_id
import com.lings.venera.generated.resources.source_check_comics
import com.lings.venera.generated.resources.source_check_details
import com.lings.venera.generated.resources.source_check_empty
import com.lings.venera.generated.resources.source_check_image
import com.lings.venera.generated.resources.source_check_none
import com.lings.venera.generated.resources.source_check_ok
import com.lings.venera.generated.resources.source_check_page_count
import com.lings.venera.generated.resources.source_check_pages
import com.lings.venera.generated.resources.source_check_pick
import com.lings.venera.generated.resources.source_check_recheck
import com.lings.venera.generated.resources.source_check_start
import com.lings.venera.generated.resources.source_check_stop
import com.lings.venera.generated.resources.source_check_summary
import com.lings.venera.generated.resources.source_check_timeout
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.source.SourceAvailabilityChecker
import com.lings.venera.source.SourceCheckFailureKind
import com.lings.venera.source.SourceCheckReport
import com.lings.venera.source.SourceCheckStatus
import com.lings.venera.source.SourceCheckStep
import com.lings.venera.ui.components.AppBottomSheet
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Remove2
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun AppContainer.sourceChecker() =
    SourceAvailabilityChecker(sourceService, RepositorySourceImageProbe(imageRepository, fileSystem))

/** Checks one source and lets the user retry or name the comic to test. Closing the sheet stops the check. */
@Composable
internal fun SourceCheckSheet(
    container: AppContainer,
    sourceKey: String,
    sourceName: String,
    onDismissRequest: () -> Unit,
) {
    val checker = remember(container) { container.sourceChecker() }
    var report by remember(sourceKey) { mutableStateOf(SourceCheckReport(sourceKey)) }
    var job by remember(sourceKey) { mutableStateOf<Job?>(null) }
    var showPick by remember(sourceKey) { mutableStateOf(false) }
    val comicId = remember(sourceKey) { TextFieldState() }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun start(id: String?) {
        job?.cancel()
        report = SourceCheckReport(sourceKey, id)
        job =
            scope.launch {
                try {
                    checker.check(sourceKey, id) { report = it }
                } catch (cancelled: CancellationException) {
                    report = report.stopped()
                    throw cancelled
                }
            }
    }
    LaunchedEffect(sourceKey) { start(null) }
    AppFeedbackEffect(message) { message = null }
    AppDialog(
        show = showPick,
        title = stringResource(Res.string.source_check_pick),
        onDismissRequest = { showPick = false },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.source_check_start),
        confirmEnabled = comicId.text.isNotBlank(),
        onConfirm = {
            showPick = false
            start(comicId.text.toString().trim())
        },
    ) {
        TextField(
            state = comicId,
            label = stringResource(Res.string.source_check_comic_id),
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    SourceCheckSheetView(
        sourceName = sourceName,
        report = report,
        onDismissRequest = {
            job?.cancel()
            onDismissRequest()
        },
        onCopy = { text ->
            scope.launch {
                container.platformServices.writeClipboardText(text)
                message = getString(Res.string.copied)
            }
        },
        onRecheck = { start(report.comicId) },
        onStop = { job?.cancel() },
        onPick = { showPick = true },
    )
}

@Composable
internal fun SourceCheckSheetView(
    sourceName: String,
    report: SourceCheckReport,
    onDismissRequest: () -> Unit,
    onCopy: (String) -> Unit,
    onRecheck: () -> Unit,
    onStop: () -> Unit,
    onPick: () -> Unit,
) {
    AppBottomSheet(
        show = true,
        title = stringResource(Res.string.source_check),
        onDismissRequest = onDismissRequest,
        dismissText = stringResource(Res.string.close),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = listOfNotNull(sourceName, report.comicId).joinToString(" · "),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            SourceCheckStep.entries.forEach { step ->
                val status = report[step]
                SourceCheckRow(
                    title = stepLabel(step),
                    detail = stepDetail(step, status),
                    status = status,
                    error = (status as? SourceCheckStatus.Failed)?.message?.takeIf(String::isNotBlank),
                    onCopy = onCopy,
                )
            }
        }
        val running = !report.finished
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (running) {
                AppInlineAction(text = stringResource(Res.string.source_check_stop), onClick = onStop)
            } else {
                AppInlineAction(
                    text = stringResource(Res.string.source_check_recheck),
                    icon = MiuixIcons.Symbol.Refresh.vector,
                    onClick = onRecheck,
                )
            }
            AppInlineAction(
                text = stringResource(Res.string.source_check_pick),
                enabled = !running,
                onClick = onPick,
            )
        }
    }
}

/** Checks every enabled source two at a time and lists the failures first. */
@Composable
internal fun SourceCheckAllSheet(
    container: AppContainer,
    sources: List<ComicSourceInfo>,
    onDismissRequest: () -> Unit,
) {
    val checker = remember(container) { container.sourceChecker() }
    var reports by remember { mutableStateOf<Map<String, SourceCheckReport>>(emptyMap()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keys = remember(sources) { sources.map(ComicSourceInfo::key) }

    fun start() {
        job?.cancel()
        job =
            scope.launch {
                try {
                    checker.checkAll(keys) { reports = it }
                } catch (cancelled: CancellationException) {
                    reports = reports.mapValues { (_, report) -> if (report.finished) report else report.stopped() }
                    throw cancelled
                }
            }
    }
    LaunchedEffect(keys) { start() }
    AppFeedbackEffect(message) { message = null }
    SourceCheckAllSheetView(
        sources = sources,
        reports = reports,
        onDismissRequest = {
            job?.cancel()
            onDismissRequest()
        },
        onCopy = { text ->
            scope.launch {
                container.platformServices.writeClipboardText(text)
                message = getString(Res.string.copied)
            }
        },
        onRecheck = ::start,
        onStop = { job?.cancel() },
    )
}

@Composable
internal fun SourceCheckAllSheetView(
    sources: List<ComicSourceInfo>,
    reports: Map<String, SourceCheckReport>,
    onDismissRequest: () -> Unit,
    onCopy: (String) -> Unit,
    onRecheck: () -> Unit,
    onStop: () -> Unit,
) {
    val rows =
        sources
            .map { source -> source to (reports[source.key] ?: SourceCheckReport(source.key)) }
            .sortedBy { (_, report) -> report.rank() }
    val running = rows.any { (_, report) -> !report.finished }
    val passedCount = rows.count { (_, report) -> report.passed }
    AppBottomSheet(
        show = true,
        title = stringResource(Res.string.source_check_all),
        onDismissRequest = onDismissRequest,
        dismissText = stringResource(Res.string.close),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
        ) {
            if (rows.isEmpty()) {
                Text(
                    text = stringResource(Res.string.source_check_none),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                Text(
                    text = stringResource(Res.string.source_check_summary, passedCount, rows.size),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            rows.forEach { (source, report) ->
                val failedStep = report.failedStep
                val failed = failedStep?.let { report[it] as? SourceCheckStatus.Failed }
                val overall: SourceCheckStatus =
                    when {
                        failed != null -> failed

                        report.passed -> SourceCheckStatus.Passed()

                        report.statuses.any { it is SourceCheckStatus.Running } ||
                            report.statuses.any { it is SourceCheckStatus.Passed } -> SourceCheckStatus.Running

                        else -> SourceCheckStatus.Pending
                    }
                SourceCheckRow(
                    title = source.name,
                    detail =
                        when {
                            failedStep != null && failed != null -> {
                                listOfNotNull(stepLabel(failedStep), failureKindText(failed)).joinToString(" · ")
                            }

                            report.passed -> {
                                stringResource(Res.string.source_check_ok)
                            }

                            else -> {
                                null
                            }
                        },
                    status = overall,
                    error = failed?.message?.takeIf(String::isNotBlank),
                    onCopy = onCopy,
                    expandedByDefault = false,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (running) {
                AppInlineAction(text = stringResource(Res.string.source_check_stop), onClick = onStop)
            } else {
                AppInlineAction(
                    text = stringResource(Res.string.source_check_recheck),
                    icon = MiuixIcons.Symbol.Refresh.vector,
                    onClick = onRecheck,
                )
            }
        }
    }
}

/** Failures first, then what is still running, then what has passed. */
private fun SourceCheckReport.rank(): Int =
    when {
        failedStep != null -> 0
        !finished -> 1
        else -> 2
    }

/** A cancelled check keeps what it learned; steps that never ran become skipped. */
private fun SourceCheckReport.stopped(): SourceCheckReport =
    copy(
        statuses =
            statuses.map { status ->
                if (status is SourceCheckStatus.Running || status is SourceCheckStatus.Pending) {
                    SourceCheckStatus.Skipped
                } else {
                    status
                }
            },
        finished = true,
    )

@Composable
private fun stepLabel(step: SourceCheckStep): String =
    stringResource(
        when (step) {
            SourceCheckStep.Catalog -> Res.string.source_check_catalog
            SourceCheckStep.Details -> Res.string.source_check_details
            SourceCheckStep.Pages -> Res.string.source_check_pages
            SourceCheckStep.Image -> Res.string.source_check_image
        },
    )

@Composable
private fun failureKindText(status: SourceCheckStatus.Failed): String? =
    when (status.kind) {
        SourceCheckFailureKind.Timeout -> stringResource(Res.string.source_check_timeout)
        SourceCheckFailureKind.Empty -> stringResource(Res.string.source_check_empty)
        SourceCheckFailureKind.Error -> null
    }

@Composable
private fun stepDetail(
    step: SourceCheckStep,
    status: SourceCheckStatus,
): String? =
    when (status) {
        is SourceCheckStatus.Passed -> {
            when (step) {
                SourceCheckStep.Catalog -> {
                    status.count?.let { stringResource(Res.string.source_check_comics, it) }
                }

                SourceCheckStep.Details -> {
                    listOfNotNull(
                        status.label,
                        status.count?.let { stringResource(Res.string.source_check_chapters, it) },
                    ).joinToString(" · ").ifEmpty { null }
                }

                SourceCheckStep.Pages -> {
                    status.count?.let { stringResource(Res.string.source_check_page_count, it) }
                }

                SourceCheckStep.Image -> {
                    status.label
                }
            }
        }

        is SourceCheckStatus.Failed -> {
            failureKindText(status)
        }

        else -> {
            null
        }
    }

/** One line per step. A failed row with an error shows it in full, and long-pressing the row copies it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceCheckRow(
    title: String,
    detail: String?,
    status: SourceCheckStatus,
    error: String?,
    onCopy: (String) -> Unit,
    expandedByDefault: Boolean = true,
) {
    var expanded by remember(error) { mutableStateOf(expandedByDefault) }
    val expandable = error != null
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    enabled = expandable,
                    role = Role.Button,
                    onClick = { expanded = !expanded },
                    onLongClick = { error?.let(onCopy) },
                ).padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SourceCheckGlyph(status)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.main,
                    color =
                        if (status is SourceCheckStatus.Skipped || status is SourceCheckStatus.Pending) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail != null) {
                    Text(
                        text = detail,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (expandable) {
                Icon(
                    imageVector =
                        if (expanded) {
                            MiuixIcons.Symbol.ExpandLess.vector
                        } else {
                            MiuixIcons.Symbol.ExpandMore1.vector
                        },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        if (expandable && expanded) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 36.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = error,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = ERROR_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
                AppInlineAction(
                    text = stringResource(Res.string.copy),
                    icon = MiuixIcons.Symbol.Copy.vector,
                    filled = false,
                    onClick = { onCopy(error) },
                )
            }
        }
    }
}

@Composable
private fun SourceCheckGlyph(status: SourceCheckStatus) {
    val colors = MiuixTheme.colorScheme
    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        when (status) {
            SourceCheckStatus.Running -> {
                InfiniteProgressIndicator(color = colors.onSurface, size = 18.dp)
            }

            is SourceCheckStatus.Passed -> {
                Icon(
                    MiuixIcons.Symbol.Ok.vector,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colors.onSurface,
                )
            }

            is SourceCheckStatus.Failed -> {
                Icon(
                    MiuixIcons.Symbol.Close1.vector,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colors.error,
                )
            }

            SourceCheckStatus.Pending, SourceCheckStatus.Skipped -> {
                Icon(
                    MiuixIcons.Symbol.Remove2.vector,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colors.onSurfaceVariantSummary.copy(alpha = 0.6f),
                )
            }
        }
    }
}

private const val ERROR_MAX_LINES = 12
