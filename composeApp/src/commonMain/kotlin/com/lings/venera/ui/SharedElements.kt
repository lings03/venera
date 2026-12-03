package com.lings.venera.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lings.venera.model.ComicKey

val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalSharedElementVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

val LocalSharedElementActive = compositionLocalOf { false }

internal val LocalComicCoverPreviewFraction = compositionLocalOf<Float?> { null }

private val ComicCoverSharedCornerRadius = 16.dp

fun comicCoverSharedKey(
    key: ComicKey,
    scope: String? = null,
): String = "comic-cover:${key.sourceKey}:${key.id}".withSharedScope(scope)

fun comicTitleSharedKey(
    key: ComicKey,
    scope: String? = null,
): String = "comic-title:${key.sourceKey}:${key.id}".withSharedScope(scope)

private fun String.withSharedScope(scope: String?): String =
    scope?.takeIf(String::isNotBlank)?.let { value -> "$this@$value" } ?: this

@Composable
fun Modifier.sharedComicCoverElement(key: String): Modifier {
    val previewFraction = LocalComicCoverPreviewFraction.current
    val shape = RoundedCornerShape(comicCoverSharedCornerRadius(previewFraction))
    val sharedElement = sharedComicElement(key, overlayClipShape = shape.takeIf { previewFraction == null })
    return if (previewFraction == null) sharedElement else sharedElement.clip(shape)
}

@Composable
fun sharedComicCoverContentScale(fallback: ContentScale): ContentScale {
    val previewFraction = LocalComicCoverPreviewFraction.current ?: return fallback
    return remember(previewFraction) { interpolatedComicCoverContentScale(previewFraction) }
}

internal fun interpolatedComicCoverContentScale(previewFraction: Float): ContentScale =
    InterpolatedComicCoverContentScale(previewFraction.coerceIn(0F, 1F))

internal fun comicCoverSharedCornerRadius(previewFraction: Float?): Dp =
    previewFraction
        ?.coerceIn(0F, 1F)
        ?.let { fraction -> ComicCoverSharedCornerRadius * (1F - fraction) }
        ?: ComicCoverSharedCornerRadius

@Composable
fun Modifier.sharedComicElement(key: String): Modifier = sharedComicElement(key, null)

@Composable
private fun Modifier.sharedComicElement(
    key: String,
    overlayClipShape: Shape?,
): Modifier {
    val scope = LocalSharedTransitionScope.current ?: return this
    if (!LocalSharedElementActive.current) return this
    val visibilityScope = LocalSharedElementVisibilityScope.current ?: return this
    return with(scope) {
        val sharedContentState = rememberSharedContentState(key)
        if (overlayClipShape == null) {
            this@sharedComicElement.sharedElement(
                sharedContentState = sharedContentState,
                animatedVisibilityScope = visibilityScope,
            )
        } else {
            this@sharedComicElement.sharedElement(
                sharedContentState = sharedContentState,
                animatedVisibilityScope = visibilityScope,
                clipInOverlayDuringTransition = OverlayClip(overlayClipShape),
            )
        }
    }
}

@Immutable
private class InterpolatedComicCoverContentScale(
    private val previewFraction: Float,
) : ContentScale {
    override fun computeScaleFactor(
        srcSize: Size,
        dstSize: Size,
    ): ScaleFactor {
        val crop = ContentScale.Crop.computeScaleFactor(srcSize, dstSize)
        val fit = ContentScale.Fit.computeScaleFactor(srcSize, dstSize)
        return ScaleFactor(
            scaleX = crop.scaleX + (fit.scaleX - crop.scaleX) * previewFraction,
            scaleY = crop.scaleY + (fit.scaleY - crop.scaleY) * previewFraction,
        )
    }
}
