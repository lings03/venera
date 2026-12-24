package com.lings.venera.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.NotesFill
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.SelectAll

@Immutable
data class SelectableIcon(
    val outlined: ImageVector,
    val filled: ImageVector,
) {
    fun forState(selected: Boolean): ImageVector = if (selected) filled else outlined
}

object VeneraIcons {
    val Home: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(homeIcon(filled = false), homeIcon(filled = true))
    }

    val Favorites: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(MiuixIcons.Symbol.Favorites.vector, MiuixIcons.Symbol.FavoritesFill.vector)
    }

    val Explore: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(exploreIcon(filled = false), exploreIcon(filled = true))
    }

    val Categories: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(MiuixIcons.Symbol.GridView.vector, MiuixIcons.Symbol.GridView.vector)
    }

    val ReadLater: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(MiuixIcons.Symbol.Notes.vector, MiuixIcons.Symbol.NotesFill.vector)
    }

    val AutoPageTurning: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(MiuixIcons.Symbol.Play.vector, MiuixIcons.Symbol.Pause.vector)
    }

    val VoteUp: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(voteIcon(up = true, filled = false), voteIcon(up = true, filled = true))
    }

    val VoteDown: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(voteIcon(up = false, filled = false), voteIcon(up = false, filled = true))
    }

    val Selection: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(MiuixIcons.Symbol.SelectAll.vector, MiuixIcons.Symbol.Ok.vector)
    }

    val Cloud: SelectableIcon by lazy(LazyThreadSafetyMode.NONE) {
        SelectableIcon(MiuixIcons.Symbol.CloudFill.vector, MiuixIcons.Symbol.CloudFill.vector)
    }

    val Comments: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        buildIcon("Comments.Outlined") {
            addOutlinedPath {
                moveTo(12F, 3F)
                curveTo(6.75F, 3F, 2.5F, 6.5F, 2.5F, 10.75F)
                curveTo(2.5F, 13.5F, 4.25F, 16F, 7F, 17.25F)
                lineTo(6F, 21F)
                lineTo(11F, 18.5F)
                horizontalLineTo(12F)
                curveTo(17.25F, 18.5F, 21.5F, 15F, 21.5F, 10.75F)
                curveTo(21.5F, 6.5F, 17.25F, 3F, 12F, 3F)
                close()
            }
        }
    }

    val History: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        buildIcon("History.Outlined") {
            addOutlinedPath {
                addCircle(12F, 12F, 9F)
                moveTo(12F, 6F)
                verticalLineTo(12F)
                horizontalLineTo(16.5F)
            }
        }
    }

    val Book: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        buildIcon("Book.Outlined") {
            addOutlinedPath {
                moveTo(12F, 5F)
                curveTo(9.5F, 3.2F, 6F, 2.8F, 3F, 3.5F)
                verticalLineTo(19F)
                curveTo(6F, 18.3F, 9.5F, 18.7F, 12F, 20.5F)
                curveTo(14.5F, 18.7F, 18F, 18.3F, 21F, 19F)
                verticalLineTo(3.5F)
                curveTo(18F, 2.8F, 14.5F, 3.2F, 12F, 5F)
                close()
                moveTo(12F, 5F)
                verticalLineTo(20.5F)
            }
        }
    }

    val Upload: ImageVector by lazy(LazyThreadSafetyMode.NONE) { cloudTransferIcon(upload = true) }

    val Download: ImageVector by lazy(LazyThreadSafetyMode.NONE) { cloudTransferIcon(upload = false) }
}

private val iconBrush = SolidColor(Color.Black)

private fun buildIcon(
    name: String,
    block: ImageVector.Builder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24F,
            viewportHeight = 24F,
        ).apply(block)
        .build()

private fun ImageVector.Builder.addOutlinedPath(block: PathBuilder.() -> Unit) {
    addPath(
        pathData = PathBuilder().apply(block).nodes,
        fill = null,
        stroke = iconBrush,
        strokeLineWidth = 1.9F,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
}

private fun ImageVector.Builder.addFilledPath(
    pathFillType: PathFillType = PathFillType.NonZero,
    block: PathBuilder.() -> Unit,
) {
    addPath(
        pathData = PathBuilder().apply(block).nodes,
        pathFillType = pathFillType,
        fill = iconBrush,
    )
}

private fun PathBuilder.addCircle(
    centerX: Float,
    centerY: Float,
    radius: Float,
) {
    val control = radius * 0.5522848F
    moveTo(centerX + radius, centerY)
    curveTo(centerX + radius, centerY + control, centerX + control, centerY + radius, centerX, centerY + radius)
    curveTo(centerX - control, centerY + radius, centerX - radius, centerY + control, centerX - radius, centerY)
    curveTo(centerX - radius, centerY - control, centerX - control, centerY - radius, centerX, centerY - radius)
    curveTo(centerX + control, centerY - radius, centerX + radius, centerY - control, centerX + radius, centerY)
    close()
}

private fun homeIcon(filled: Boolean): ImageVector =
    buildIcon(if (filled) "Home.Filled" else "Home.Outlined") {
        if (filled) {
            addFilledPath {
                moveTo(2F, 10.5F)
                lineTo(12F, 2F)
                lineTo(22F, 10.5F)
                lineTo(19F, 10.5F)
                lineTo(19F, 21F)
                lineTo(14F, 21F)
                lineTo(14F, 15F)
                lineTo(10F, 15F)
                lineTo(10F, 21F)
                lineTo(5F, 21F)
                lineTo(5F, 10.5F)
                close()
            }
        } else {
            addOutlinedPath {
                moveTo(3F, 10.5F)
                lineTo(12F, 3F)
                lineTo(21F, 10.5F)
                moveTo(5.5F, 8.6F)
                verticalLineTo(20F)
                horizontalLineTo(9.5F)
                verticalLineTo(14F)
                horizontalLineTo(14.5F)
                verticalLineTo(20F)
                horizontalLineTo(18.5F)
                verticalLineTo(8.6F)
            }
        }
    }

private fun exploreIcon(filled: Boolean): ImageVector =
    buildIcon(if (filled) "Explore.Filled" else "Explore.Outlined") {
        if (filled) {
            addFilledPath(PathFillType.EvenOdd) {
                addCircle(12F, 12F, 10F)
                moveTo(16.2F, 7.8F)
                lineTo(13.6F, 13.6F)
                lineTo(7.8F, 16.2F)
                lineTo(10.4F, 10.4F)
                close()
            }
        } else {
            addOutlinedPath {
                addCircle(12F, 12F, 9F)
                moveTo(16F, 8F)
                lineTo(13.5F, 13.5F)
                lineTo(8F, 16F)
                lineTo(10.5F, 10.5F)
                close()
            }
        }
    }

/**
 * Upload and download share one cloud whose base is open, so the arrow can pass through it at a
 * readable size and the pair differs only in direction.
 */
private fun cloudTransferIcon(upload: Boolean): ImageVector =
    buildIcon(if (upload) "CloudUpload.Outlined" else "CloudDownload.Outlined") {
        addOutlinedPath {
            moveTo(5.75F, 16.53F)
            arcTo(3.5F, 3.5F, 0F, isMoreThanHalf = false, isPositiveArc = true, x1 = 5.707F, y1 = 10.494F)
            arcTo(5.5F, 5.5F, 0F, isMoreThanHalf = false, isPositiveArc = true, x1 = 11F, y1 = 3.5F)
            arcTo(5.5F, 5.5F, 0F, isMoreThanHalf = false, isPositiveArc = true, x1 = 16.5F, y1 = 9F)
            arcTo(4F, 4F, 0F, isMoreThanHalf = false, isPositiveArc = true, x1 = 18.5F, y1 = 16.464F)
            if (upload) {
                moveTo(12F, 20.5F)
                verticalLineTo(11F)
                moveTo(8.75F, 14.25F)
                lineTo(12F, 11F)
                lineTo(15.25F, 14.25F)
            } else {
                moveTo(12F, 10.5F)
                verticalLineTo(20.5F)
                moveTo(8.75F, 17.25F)
                lineTo(12F, 20.5F)
                lineTo(15.25F, 17.25F)
            }
        }
    }

private fun voteIcon(
    up: Boolean,
    filled: Boolean,
): ImageVector =
    buildIcon("Vote${if (up) "Up" else "Down"}.${if (filled) "Filled" else "Outlined"}") {
        val arrow: PathBuilder.() -> Unit = {
            if (up) {
                moveTo(12F, 4F)
                lineTo(20F, 14F)
                lineTo(15.5F, 14F)
                lineTo(15.5F, 20F)
                lineTo(8.5F, 20F)
                lineTo(8.5F, 14F)
                lineTo(4F, 14F)
            } else {
                moveTo(12F, 20F)
                lineTo(4F, 10F)
                lineTo(8.5F, 10F)
                lineTo(8.5F, 4F)
                lineTo(15.5F, 4F)
                lineTo(15.5F, 10F)
                lineTo(20F, 10F)
            }
            close()
        }
        if (filled) addFilledPath(block = arrow) else addOutlinedPath(block = arrow)
    }
