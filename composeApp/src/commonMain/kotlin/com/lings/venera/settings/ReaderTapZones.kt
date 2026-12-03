package com.lings.venera.settings

import kotlinx.serialization.Serializable

/** What a tap on an edge region does. [None] leaves the region to the centre menu zone. */
enum class ReaderTapAction(
    val storageValue: String,
) {
    Previous("previous"),
    Next("next"),
    None("none"),
    ;

    fun cycled(): ReaderTapAction =
        when (this) {
            Previous -> Next
            Next -> None
            None -> Previous
        }

    fun swapped(): ReaderTapAction =
        when (this) {
            Previous -> Next
            Next -> Previous
            None -> None
        }

    companion object {
        fun fromStorageValue(value: String): ReaderTapAction =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: None
    }
}

/**
 * Edge regions around the centre menu zone, described for left-to-right reading. Right-to-left modes
 * mirror left and right at tap time. Actions are stored as strings so an unknown value cannot break
 * decoding the whole settings file.
 */
@Serializable
data class ReaderTapZones(
    val left: String = ReaderTapAction.Previous.storageValue,
    val right: String = ReaderTapAction.Next.storageValue,
    val top: String = ReaderTapAction.None.storageValue,
    val bottom: String = ReaderTapAction.None.storageValue,
) {
    constructor(
        left: ReaderTapAction,
        right: ReaderTapAction,
        top: ReaderTapAction,
        bottom: ReaderTapAction,
    ) : this(left.storageValue, right.storageValue, top.storageValue, bottom.storageValue)

    fun action(region: ReaderTapRegion): ReaderTapAction =
        when (region) {
            ReaderTapRegion.Left -> ReaderTapAction.fromStorageValue(left)
            ReaderTapRegion.Right -> ReaderTapAction.fromStorageValue(right)
            ReaderTapRegion.Top -> ReaderTapAction.fromStorageValue(top)
            ReaderTapRegion.Bottom -> ReaderTapAction.fromStorageValue(bottom)
            ReaderTapRegion.Center -> ReaderTapAction.None
        }

    fun with(
        region: ReaderTapRegion,
        action: ReaderTapAction,
    ): ReaderTapZones =
        when (region) {
            ReaderTapRegion.Left -> copy(left = action.storageValue)
            ReaderTapRegion.Right -> copy(right = action.storageValue)
            ReaderTapRegion.Top -> copy(top = action.storageValue)
            ReaderTapRegion.Bottom -> copy(bottom = action.storageValue)
            ReaderTapRegion.Center -> this
        }

    fun mirrored(): ReaderTapZones = copy(left = right, right = left)

    fun swapped(): ReaderTapZones =
        ReaderTapZones(
            left = action(ReaderTapRegion.Left).swapped(),
            right = action(ReaderTapRegion.Right).swapped(),
            top = action(ReaderTapRegion.Top).swapped(),
            bottom = action(ReaderTapRegion.Bottom).swapped(),
        )

    fun normalized(): ReaderTapZones =
        ReaderTapZones(
            left = action(ReaderTapRegion.Left),
            right = action(ReaderTapRegion.Right),
            top = action(ReaderTapRegion.Top),
            bottom = action(ReaderTapRegion.Bottom),
        )
}

enum class ReaderTapRegion { Left, Right, Top, Bottom, Center }

enum class ReaderTapPreset(
    val storageValue: String,
    private val zones: ReaderTapZones?,
) {
    /** Left–right in horizontal modes and top–bottom in vertical ones, which is the original behaviour. */
    Auto("auto", null),
    LeftRight(
        "leftRight",
        ReaderTapZones(ReaderTapAction.Previous, ReaderTapAction.Next, ReaderTapAction.None, ReaderTapAction.None),
    ),
    TopBottom(
        "topBottom",
        ReaderTapZones(ReaderTapAction.None, ReaderTapAction.None, ReaderTapAction.Previous, ReaderTapAction.Next),
    ),
    LShape(
        "lShape",
        ReaderTapZones(ReaderTapAction.Previous, ReaderTapAction.Next, ReaderTapAction.Previous, ReaderTapAction.Next),
    ),
    Edges(
        "edges",
        ReaderTapZones(ReaderTapAction.Next, ReaderTapAction.Next, ReaderTapAction.None, ReaderTapAction.Previous),
    ),
    Custom("custom", null),
    ;

    /** The zones before right-to-left mirroring and the reverse switch are applied. */
    fun zones(
        custom: ReaderTapZones,
        vertical: Boolean,
    ): ReaderTapZones =
        when (this) {
            Auto -> if (vertical) TopBottom.zones!! else LeftRight.zones!!
            Custom -> custom.normalized()
            else -> zones!!
        }

    companion object {
        fun fromStorageValue(value: String): ReaderTapPreset =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: Auto
    }
}

enum class ReaderTapResult { Menu, Previous, Next }

/** Taps inside this fraction of each edge belong to the edge regions; the rest is the menu zone. */
internal const val READER_TAP_EDGE_FRACTION = 0.32F

/** The 3 × 3 cell a tap lands in, as column and row in -1..1. */
internal fun readerTapCell(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
): Pair<Int, Int> {
    fun band(
        value: Float,
        extent: Float,
    ): Int {
        if (extent <= 0F || !value.isFinite()) return 0
        val fraction = value / extent
        return when {
            fraction < READER_TAP_EDGE_FRACTION -> -1
            fraction > 1F - READER_TAP_EDGE_FRACTION -> 1
            else -> 0
        }
    }
    return band(x, width) to band(y, height)
}

/**
 * Which region owns a cell. Side regions run the full height and win the corners; a side set to
 * [ReaderTapAction.None] gives its corners to the top or bottom region, and unused cells fall back
 * to the menu zone. This keeps both original layouts: full-height columns for left–right and
 * full-width bands for top–bottom.
 */
internal fun readerTapRegionForCell(
    column: Int,
    row: Int,
    zones: ReaderTapZones,
): ReaderTapRegion {
    val side =
        when (column) {
            -1 -> ReaderTapRegion.Left
            1 -> ReaderTapRegion.Right
            else -> null
        }
    val band =
        when (row) {
            -1 -> ReaderTapRegion.Top
            1 -> ReaderTapRegion.Bottom
            else -> null
        }
    return when {
        side != null && band == null -> {
            side.takeIf { zones.action(it) != ReaderTapAction.None }
        }

        side == null && band != null -> {
            band.takeIf { zones.action(it) != ReaderTapAction.None }
        }

        side != null && band != null -> {
            side.takeIf { zones.action(it) != ReaderTapAction.None }
                ?: band.takeIf { zones.action(it) != ReaderTapAction.None }
        }

        else -> {
            null
        }
    } ?: ReaderTapRegion.Center
}

/**
 * The zones a reader hit-tests, mirrored for right-to-left reading. The reverse switch stays with the
 * readers, which apply it to the resulting direction as before.
 */
fun AppSettings.readerTapLayout(
    vertical: Boolean,
    rightToLeft: Boolean,
): ReaderTapZones {
    val base = ReaderTapPreset.fromStorageValue(readerTapZonePreset).zones(readerTapZones, vertical)
    return if (rightToLeft) base.mirrored() else base
}

/** What a tap actually does in each region, as the settings diagram shows it. */
fun AppSettings.readerTapDisplayLayout(
    vertical: Boolean,
    rightToLeft: Boolean,
): ReaderTapZones = readerTapLayout(vertical, rightToLeft).let { if (reverseTapToTurnPages) it.swapped() else it }

/** Converts zones edited in the runtime layout back to the stored, left-to-right form. */
fun storedReaderTapZones(
    layout: ReaderTapZones,
    rightToLeft: Boolean,
    reversed: Boolean,
): ReaderTapZones {
    val unswapped = if (reversed) layout.swapped() else layout
    return if (rightToLeft) unswapped.mirrored() else unswapped
}

internal fun readerTapResult(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    layout: ReaderTapZones,
): ReaderTapResult {
    val (column, row) = readerTapCell(x, y, width, height)
    val region = readerTapRegionForCell(column, row, layout)
    return when (layout.action(region)) {
        ReaderTapAction.Previous -> ReaderTapResult.Previous
        ReaderTapAction.Next -> ReaderTapResult.Next
        ReaderTapAction.None -> ReaderTapResult.Menu
    }
}
