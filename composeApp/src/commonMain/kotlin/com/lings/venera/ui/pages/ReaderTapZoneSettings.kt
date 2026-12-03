package com.lings.venera.ui.pages

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.custom
import com.lings.venera.generated.resources.reader_tap_zones
import com.lings.venera.generated.resources.tap_zone_menu
import com.lings.venera.generated.resources.tap_zone_next
import com.lings.venera.generated.resources.tap_zone_previous
import com.lings.venera.generated.resources.tap_zones_auto
import com.lings.venera.generated.resources.tap_zones_edges
import com.lings.venera.generated.resources.tap_zones_edit_hint
import com.lings.venera.generated.resources.tap_zones_l_shape
import com.lings.venera.generated.resources.tap_zones_left_right
import com.lings.venera.generated.resources.tap_zones_top_bottom
import com.lings.venera.model.ReaderMode
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.READER_TAP_EDGE_FRACTION
import com.lings.venera.settings.ReaderTapAction
import com.lings.venera.settings.ReaderTapPreset
import com.lings.venera.settings.ReaderTapRegion
import com.lings.venera.settings.ReaderTapZones
import com.lings.venera.settings.readerTapDisplayLayout
import com.lings.venera.settings.readerTapRegionForCell
import com.lings.venera.settings.storedReaderTapZones
import com.lings.venera.ui.components.AppDropdownPreference
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val READER_TAP_PRESET_ORDER =
    listOf(
        ReaderTapPreset.Auto,
        ReaderTapPreset.LeftRight,
        ReaderTapPreset.TopBottom,
        ReaderTapPreset.LShape,
        ReaderTapPreset.Edges,
        ReaderTapPreset.Custom,
    )

/**
 * Preset picker plus a phone-shaped diagram of what each area does for the current reading mode.
 * Tapping an area cycles previous, next and menu, and switches the preset to Custom.
 */
@Composable
internal fun ReaderTapZoneSettings(
    settings: AppSettings,
    onChange: (preset: ReaderTapPreset, customZones: ReaderTapZones?) -> Unit,
) {
    val readerMode = ReaderMode.fromStorageValue(settings.readerMode)
    val vertical = readerMode.isVerticalReaderMode()
    val rightToLeft = readerMode.isRightToLeftReaderMode()
    val reversed = settings.reverseTapToTurnPages
    val preset = ReaderTapPreset.fromStorageValue(settings.readerTapZonePreset)
    val layout = settings.readerTapDisplayLayout(vertical, rightToLeft)
    AppDropdownPreference(
        title = stringResource(Res.string.reader_tap_zones),
        items = READER_TAP_PRESET_ORDER.map { it.label() },
        selectedIndex = READER_TAP_PRESET_ORDER.indexOf(preset),
        onSelectedIndexChange = { index ->
            val selected = READER_TAP_PRESET_ORDER[index]
            if (selected == ReaderTapPreset.Custom) {
                // Start from what is on screen so choosing Custom changes nothing by itself.
                onChange(selected, storedReaderTapZones(layout, rightToLeft, reversed))
            } else {
                onChange(selected, null)
            }
        },
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ReaderTapZoneDiagram(
            layout = layout,
            onRegionClick = { region ->
                val edited = layout.with(region, layout.action(region).cycled())
                onChange(ReaderTapPreset.Custom, storedReaderTapZones(edited, rightToLeft, reversed))
            },
        )
        Text(
            text = stringResource(Res.string.tap_zones_edit_hint),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReaderTapPreset.label(): String =
    stringResource(
        when (this) {
            ReaderTapPreset.Auto -> Res.string.tap_zones_auto
            ReaderTapPreset.LeftRight -> Res.string.tap_zones_left_right
            ReaderTapPreset.TopBottom -> Res.string.tap_zones_top_bottom
            ReaderTapPreset.LShape -> Res.string.tap_zones_l_shape
            ReaderTapPreset.Edges -> Res.string.tap_zones_edges
            ReaderTapPreset.Custom -> Res.string.custom
        },
    )

private val DIAGRAM_WIDTH = 152.dp
private val DIAGRAM_HEIGHT = 272.dp
private val FRAME_RADIUS = 26.dp
private val FRAME_PADDING = 5.dp
private val SCREEN_RADIUS = 21.dp
private val TILE_GAP = 3.dp
private val TILE_RADIUS = 9.dp
private const val DIAGRAM_ANIMATION_MILLIS = 180

private val CELL_BOUNDS = listOf(0F, READER_TAP_EDGE_FRACTION, 1F - READER_TAP_EDGE_FRACTION, 1F)

/** The region a tap on a diagram cell edits. Corners edit whichever region owns them, else the side. */
internal fun readerTapDiagramEditRegion(
    column: Int,
    row: Int,
    layout: ReaderTapZones,
): ReaderTapRegion? {
    if (column == 0 && row == 0) return null
    val owner = readerTapRegionForCell(column, row, layout)
    if (owner != ReaderTapRegion.Center) return owner
    return when {
        column == -1 -> ReaderTapRegion.Left
        column == 1 -> ReaderTapRegion.Right
        row == -1 -> ReaderTapRegion.Top
        else -> ReaderTapRegion.Bottom
    }
}

@Composable
private fun ReaderTapZoneDiagram(
    layout: ReaderTapZones,
    onRegionClick: (ReaderTapRegion) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val cells = remember { (-1..1).flatMap { row -> (-1..1).map { column -> column to row } } }
    val owners = cells.associateWith { (column, row) -> readerTapRegionForCell(column, row, layout) }

    @Composable
    fun fill(action: ReaderTapAction): Color =
        when (action) {
            ReaderTapAction.Next -> colors.primary
            ReaderTapAction.Previous -> colors.primary.copy(alpha = 0.2F)
            ReaderTapAction.None -> colors.onSurface.copy(alpha = 0.07F)
        }
    val cellColors =
        cells.map { cell ->
            val color by animateColorAsState(
                targetValue = fill(layout.action(owners.getValue(cell))),
                animationSpec = tween(DIAGRAM_ANIMATION_MILLIS),
                label = "tapZoneCell",
            )
            color
        }
    Box(
        modifier =
            Modifier
                .size(DIAGRAM_WIDTH, DIAGRAM_HEIGHT)
                .border(1.5.dp, colors.onSurface.copy(alpha = 0.16F), RoundedCornerShape(FRAME_RADIUS))
                .padding(FRAME_PADDING)
                .clip(RoundedCornerShape(SCREEN_RADIUS))
                .background(colors.onSurface.copy(alpha = 0.03F)),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val width = maxWidth
            val height = maxHeight
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gap = TILE_GAP.toPx()
                val radius = CornerRadius(TILE_RADIUS.toPx())
                // Cells of one area overlap slightly and merge into one shape, so no seam shows.
                val areas = mutableMapOf<ReaderTapRegion, Pair<Path, Color>>()
                cells.forEachIndexed { index, cell ->
                    val (column, row) = cell
                    val owner = owners.getValue(cell)

                    fun joins(
                        dx: Int,
                        dy: Int,
                    ): Boolean {
                        val neighbor = (column + dx) to (row + dy)
                        return neighbor in owners && owners.getValue(neighbor) == owner
                    }

                    fun edge(
                        dx: Int,
                        dy: Int,
                    ): Float {
                        val neighbor = (column + dx) to (row + dy)
                        return when {
                            neighbor !in owners -> 0F
                            joins(dx, dy) -> -1F
                            else -> gap / 2F
                        }
                    }
                    val left = CELL_BOUNDS[column + 1] * size.width + edge(-1, 0)
                    val right = CELL_BOUNDS[column + 2] * size.width - edge(1, 0)
                    val top = CELL_BOUNDS[row + 1] * size.height + edge(0, -1)
                    val bottom = CELL_BOUNDS[row + 2] * size.height - edge(0, 1)

                    fun corner(
                        dx: Int,
                        dy: Int,
                    ): CornerRadius = if (joins(dx, 0) || joins(0, dy)) CornerRadius.Zero else radius
                    val path =
                        Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = right,
                                    bottom = bottom,
                                    topLeftCornerRadius = corner(-1, -1),
                                    topRightCornerRadius = corner(1, -1),
                                    bottomRightCornerRadius = corner(1, 1),
                                    bottomLeftCornerRadius = corner(-1, 1),
                                ),
                            )
                        }
                    val area = areas[owner]
                    areas[owner] =
                        if (area == null) {
                            path to cellColors[index]
                        } else {
                            Path.combine(PathOperation.Union, area.first, path) to area.second
                        }
                }
                areas.values.forEach { (path, color) -> drawPath(path, color) }
            }
            // One label per area, centred on the area when it is a rectangle.
            owners.values.distinct().forEach { owner ->
                val owned = cells.filter { owners.getValue(it) == owner }
                val columns = owned.map { it.first }
                val rows = owned.map { it.second }
                val rectangle = owned.size == (columns.max() - columns.min() + 1) * (rows.max() - rows.min() + 1)
                val anchor = if (rectangle || owned.size == 1) null else readerTapAnchorCell(owner, owned)
                val firstColumn = anchor?.first ?: columns.min()
                val lastColumn = anchor?.first ?: columns.max()
                val firstRow = anchor?.second ?: rows.min()
                val lastRow = anchor?.second ?: rows.max()
                val action = layout.action(owner)
                ReaderTapZoneLabel(
                    text = action.label(),
                    color =
                        when (action) {
                            ReaderTapAction.Next -> colors.onPrimary
                            ReaderTapAction.Previous -> colors.primary
                            ReaderTapAction.None -> colors.onSurfaceVariantSummary
                        },
                    x = width * CELL_BOUNDS[firstColumn + 1],
                    y = height * CELL_BOUNDS[firstRow + 1],
                    width = width * (CELL_BOUNDS[lastColumn + 2] - CELL_BOUNDS[firstColumn + 1]),
                    height = height * (CELL_BOUNDS[lastRow + 2] - CELL_BOUNDS[firstRow + 1]),
                )
            }
            cells.forEach { (column, row) ->
                val region = readerTapDiagramEditRegion(column, row, layout) ?: return@forEach
                val action = layout.action(owners.getValue(column to row))
                val description = action.label()
                Box(
                    modifier =
                        Modifier
                            .offset(width * CELL_BOUNDS[column + 1], height * CELL_BOUNDS[row + 1])
                            .size(
                                width * (CELL_BOUNDS[column + 2] - CELL_BOUNDS[column + 1]),
                                height * (CELL_BOUNDS[row + 2] - CELL_BOUNDS[row + 1]),
                            ).semantics { contentDescription = description }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = { onRegionClick(region) },
                            ),
                )
            }
        }
        // Earpiece, so the outline reads as a phone held upright.
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .size(width = 26.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.onSurface.copy(alpha = 0.18F)),
        )
    }
}

private fun readerTapAnchorCell(
    owner: ReaderTapRegion,
    owned: List<Pair<Int, Int>>,
): Pair<Int, Int> {
    val preferred =
        when (owner) {
            ReaderTapRegion.Left -> -1 to 0
            ReaderTapRegion.Right -> 1 to 0
            ReaderTapRegion.Top -> 0 to -1
            ReaderTapRegion.Bottom -> 0 to 1
            ReaderTapRegion.Center -> 0 to 0
        }
    return preferred.takeIf { it in owned } ?: owned.first()
}

@Composable
private fun ReaderTapZoneLabel(
    text: String,
    color: Color,
    x: Dp,
    y: Dp,
    width: Dp,
    height: Dp,
) {
    Box(
        modifier = Modifier.offset(x, y).size(width, height).padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReaderTapAction.label(): String =
    stringResource(
        when (this) {
            ReaderTapAction.Previous -> Res.string.tap_zone_previous
            ReaderTapAction.Next -> Res.string.tap_zone_next
            ReaderTapAction.None -> Res.string.tap_zone_menu
        },
    )
