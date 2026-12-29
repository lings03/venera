package com.lings.venera.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.add_to_default_favorite_folder
import com.lings.venera.generated.resources.add_to_favorites
import com.lings.venera.generated.resources.back
import com.lings.venera.generated.resources.block
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.copy_title
import com.lings.venera.generated.resources.count_comics
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.details
import com.lings.venera.generated.resources.loading
import com.lings.venera.generated.resources.no_content
import com.lings.venera.generated.resources.pull_down_to_refresh
import com.lings.venera.generated.resources.refreshed_successfully
import com.lings.venera.generated.resources.refreshing
import com.lings.venera.generated.resources.release_to_refresh
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.Comic
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.settings.withoutBlockedTags
import com.lings.venera.source.ResolvedComicImage
import com.lings.venera.source.isVirtualComicImage
import com.lings.venera.source.resolveImageRequest
import com.lings.venera.ui.LocalAppContainer
import com.lings.venera.ui.LocalVeneraOverlayBackdrop
import com.lings.venera.ui.LocalVeneraPageBackdrop
import com.lings.venera.ui.LocalWindowFrameActive
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.captureVeneraBackdrop
import com.lings.venera.ui.comicCoverSharedKey
import com.lings.venera.ui.comicTitleSharedKey
import com.lings.venera.ui.navigation.withRootNavigationBottomPadding
import com.lings.venera.ui.rememberVeneraBackdrop
import com.lings.venera.ui.sharedComicCoverElement
import com.lings.venera.ui.sharedComicElement
import com.lings.venera.ui.vector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okio.ByteString.Companion.encodeUtf8
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Blocklist
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Clock

private const val COMIC_COVER_ASPECT_RATIO = 0.7F
private const val COMIC_BRIEF_MIN_WIDTH = 100.0
private const val COMIC_DETAILED_MIN_WIDTH = 300.0
private const val COMIC_DETAILED_COVER_WIDTH = 64.0
private const val COMIC_CARD_COMPACT_WIDTH = 108.0
private const val COMIC_ACTIONS_EXIT_MILLIS = 700L
private val COMIC_COVER_RADIUS = 12.dp
private val COMIC_COVER_BADGE_COLOR = Color.Black.copy(alpha = 0.55F)

internal fun comicCardCompactWidth(scale: Double) =
    (COMIC_CARD_COMPACT_WIDTH * scale.coerceIn(0.5, 1.5)).dp

internal fun comicGridMinimumWidth(
    displayMode: String,
    scale: Double,
): Double =
    (if (displayMode == "detailed") COMIC_DETAILED_MIN_WIDTH else COMIC_BRIEF_MIN_WIDTH) *
        scale.coerceIn(0.5, 1.5)

internal fun comicDetailedCoverWidth(scale: Double): Double =
    COMIC_DETAILED_COVER_WIDTH * scale.coerceIn(0.5, 1.5)

@Stable
class AppFeedbackState internal constructor(
    internal val snackbarHostState: SnackbarHostState,
) {
    internal var bottomPadding by mutableStateOf(0.dp)

    suspend fun show(
        message: String,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: SnackbarDuration = SnackbarDuration.Short,
    ): SnackbarResult {
        snackbarHostState.newestSnackbarData()?.dismiss()
        return snackbarHostState.showSnackbar(
            message = message,
            actionLabel = actionLabel,
            withDismissAction = withDismissAction,
            duration = duration,
        )
    }
}

val LocalAppFeedback = compositionLocalOf<AppFeedbackState> { error("App feedback is not available") }

@Composable
fun AppUiHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val feedbackState = remember { AppFeedbackState(SnackbarHostState()) }
    // The capture layer is also drawn on screen. Keep both layers clear over the desktop
    // frame so the rail and the cutouts around the rounded page reveal the same material.
    val hostColor = if (LocalWindowFrameActive.current) Color.Transparent else MiuixTheme.colorScheme.surface
    val overlayBackdrop = rememberVeneraBackdrop(backgroundColor = hostColor)
    CompositionLocalProvider(
        LocalAppFeedback provides feedbackState,
        LocalVeneraOverlayBackdrop provides overlayBackdrop,
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = hostColor,
            snackbarHost = {
                val systemInsets = WindowInsets.navigationBars.union(WindowInsets.ime)
                val systemBottom = systemInsets.asPaddingValues().calculateBottomPadding()
                SnackbarHost(
                    state = feedbackState.snackbarHostState,
                    modifier =
                        Modifier
                            .padding(bottom = (feedbackState.bottomPadding - systemBottom).coerceAtLeast(0.dp))
                            .windowInsetsPadding(systemInsets),
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            Box(Modifier.fillMaxSize().captureVeneraBackdrop(overlayBackdrop)) {
                content()
            }
        }
    }
}

@Composable
fun AppFeedbackBottomPadding(padding: Dp) {
    val feedbackState = LocalAppFeedback.current
    DisposableEffect(feedbackState, padding) {
        feedbackState.bottomPadding = padding
        onDispose {
            if (feedbackState.bottomPadding == padding) feedbackState.bottomPadding = 0.dp
        }
    }
}

@Composable
fun AppFeedbackEffect(
    message: String?,
    onConsumed: () -> Unit,
) {
    val feedbackState = LocalAppFeedback.current
    val currentOnConsumed by rememberUpdatedState(onConsumed)
    LaunchedEffect(message, feedbackState) {
        val current = message?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        feedbackState.show(current)
        currentOnConsumed()
    }
}

@Composable
fun AppDialog(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    dismissText: String? = null,
    confirmText: String? = null,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    scrollable: Boolean = true,
    onConfirm: () -> Unit = {},
    dismissEnabled: Boolean = true,
    onDismissAction: () -> Unit = onDismissRequest,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    GlassDialog(
        show = show,
        onDismissRequest = onDismissRequest,
        backdrop = LocalVeneraOverlayBackdrop.current,
        modifier = modifier,
        title = title,
        summary = summary,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (scrollable) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    content = content,
                )
            } else {
                content()
            }
            if (dismissText != null || confirmText != null) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    val textMeasurer = rememberTextMeasurer()
                    val textStyle = MiuixTheme.textStyles.button.copy(textAlign = TextAlign.Center)
                    val rowContentWidth = with(LocalDensity.current) { ((maxWidth - 12.dp) / 2 - 32.dp).toPx() }
                    val stackActions =
                        dismissText != null && confirmText != null &&
                            listOf(dismissText, confirmText).any { label ->
                                textMeasurer.measure(label, textStyle, softWrap = false, maxLines = 1).size.width >
                                    rowContentWidth
                            }
                    val dismissAction: @Composable (Modifier) -> Unit = { buttonModifier ->
                        if (dismissText != null) {
                            AppDialogButton(
                                text = dismissText,
                                modifier = buttonModifier,
                                enabled = dismissEnabled,
                                onClick = onDismissAction,
                            )
                        }
                    }
                    val confirmAction: @Composable (Modifier) -> Unit = { buttonModifier ->
                        if (confirmText != null) {
                            AppDialogButton(
                                text = confirmText,
                                modifier = buttonModifier,
                                enabled = confirmEnabled,
                                role =
                                    if (destructive) {
                                        GlassDialogButtonRole.Destructive
                                    } else {
                                        GlassDialogButtonRole.Primary
                                    },
                                onClick = onConfirm,
                            )
                        }
                    }
                    if (stackActions) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            confirmAction(Modifier.fillMaxWidth())
                            dismissAction(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            dismissAction(Modifier.weight(1f))
                            confirmAction(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: GlassDialogButtonRole = GlassDialogButtonRole.Normal,
) {
    GlassDialogButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        role = role,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.button,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Reorder arrows, drawn from the chevron because the glass Expand icons are corner brackets. */
@Composable
fun AppMoveIcon(
    up: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.onSurface,
) {
    Icon(
        imageVector = MiuixIcons.Symbol.ChevronForward.vector,
        contentDescription = contentDescription,
        modifier = modifier.graphicsLayer(rotationZ = if (up) -90F else 90F),
        tint = tint,
    )
}

enum class AppActionTone { Neutral, Primary, Destructive }

/**
 * An action that sits next to content. The pill stays small so a list of them does not outweigh what
 * they act on, while the touch target keeps 48 dp. Without [filled] it reads as a text link.
 */
@Composable
fun AppInlineAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    tone: AppActionTone = AppActionTone.Neutral,
    filled: Boolean = true,
) {
    val colors = MiuixTheme.colorScheme
    val actionable = enabled && !busy
    val accent =
        when (tone) {
            AppActionTone.Neutral -> colors.onSurface
            AppActionTone.Primary -> colors.primary
            AppActionTone.Destructive -> colors.error
        }
    val contentColor = if (actionable) accent else accent.copy(alpha = 0.38F)
    val containerColor =
        when {
            !filled -> Color.Transparent
            tone == AppActionTone.Neutral -> colors.onSurface.copy(alpha = 0.06F)
            else -> accent.copy(alpha = if (actionable) 0.12F else 0.06F)
        }
    val interactionSource = remember { MutableInteractionSource() }
    val pill = RoundedCornerShape(50)
    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = actionable,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 32.dp)
                    .clip(pill)
                    .background(containerColor)
                    .indication(interactionSource, LocalIndication.current)
                    .padding(horizontal = if (filled) 12.dp else 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (busy) {
                InfiniteProgressIndicator(color = contentColor, size = 14.dp)
            } else if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = contentColor)
            }
            Text(
                text = text,
                color = contentColor,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Keeps an overlay composed through its exit animation. Waits on frames, so it pauses with the app. */
@Composable
fun AppOverlayPresence(
    show: Boolean,
    content: @Composable (visible: Boolean) -> Unit,
) {
    var mounted by remember { mutableStateOf(show) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            mounted = true
            withFrameNanos {}
            visible = true
        } else if (mounted) {
            visible = false
            awaitFrames(APP_OVERLAY_EXIT_MILLIS)
            mounted = false
        }
    }
    if (mounted) content(visible)
}

internal suspend fun awaitFrames(millis: Long) {
    val start = withFrameMillis { it }
    while (withFrameMillis { it } - start < millis) {
        // Each suspension above is one frame.
    }
}

private const val APP_OVERLAY_EXIT_MILLIS = 500L

/**
 * For search and long lists, which need more room than a dialog and should dismiss by dragging.
 * Closing and confirming sit beside the title, so the list keeps the height.
 */
@Composable
fun AppBottomSheet(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = null,
    dismissEnabled: Boolean = true,
    confirmText: String? = null,
    confirmIcon: ImageVector = MiuixIcons.Symbol.Ok.vector,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit = {},
    // A sheet that previews its changes live keeps the content visible and may undo on close.
    enableWindowDim: Boolean = true,
    onDismissClick: () -> Unit = onDismissRequest,
    content: @Composable ColumnScope.() -> Unit,
) {
    val disabledTint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.38F)
    GlassBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        backdrop = LocalVeneraOverlayBackdrop.current,
        modifier = modifier,
        enableWindowDim = enableWindowDim,
        title = title,
        startAction =
            dismissText?.let { label ->
                {
                    VeneraIconButton(onClick = onDismissClick, enabled = dismissEnabled) {
                        Icon(
                            MiuixIcons.Symbol.Close1.vector,
                            contentDescription = label,
                            tint = if (dismissEnabled) MiuixTheme.colorScheme.onSurface else disabledTint,
                        )
                    }
                }
            },
        endAction =
            confirmText?.let { label ->
                {
                    VeneraIconButton(onClick = onConfirm, enabled = confirmEnabled) {
                        Icon(
                            confirmIcon,
                            contentDescription = label,
                            tint = if (confirmEnabled) MiuixTheme.colorScheme.primary else disabledTint,
                        )
                    }
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Column(modifier = Modifier.fillMaxWidth().weight(1F, fill = false), content = content)
        }
    }
}

@Composable
fun AppConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String = stringResource(Res.string.confirm),
    dismissText: String = stringResource(Res.string.cancel),
    destructive: Boolean = false,
) {
    AppDialog(
        show = show,
        title = title,
        onDismissRequest = onDismissRequest,
        dismissText = dismissText,
        confirmText = confirmText,
        destructive = destructive,
        onConfirm = onConfirm,
    ) {
        Text(text = message, color = MiuixTheme.colorScheme.onSurface)
    }
}

@Composable
fun RefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        contentPadding = contentPadding,
        refreshTexts =
            listOf(
                stringResource(Res.string.pull_down_to_refresh),
                stringResource(Res.string.release_to_refresh),
                stringResource(Res.string.refreshing),
                stringResource(Res.string.refreshed_successfully),
            ),
        content = content,
    )
}

@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    largeTopBar: Boolean = false,
    navigation: TopBarNavigation? = TopBarNavigation.Back,
    containerColor: Color = MiuixTheme.colorScheme.surface,
    topBarColor: Color = containerColor,
    isContentScrolled: Boolean? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = if (largeTopBar) MiuixScrollBehavior() else null
    val backdrop = rememberVeneraBackdrop()
    CompositionLocalProvider(LocalVeneraPageBackdrop provides backdrop) {
        Scaffold(
            modifier =
                modifier
                    .fillMaxSize()
                    .imePadding()
                    .then(
                        if (scrollBehavior != null) {
                            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                        } else {
                            Modifier
                        },
                    ),
            containerColor = containerColor,
            topBar = {
                VeneraTopAppBar(
                    title = title,
                    subtitle = subtitle,
                    color = topBarColor,
                    backdrop = backdrop,
                    navigation = navigation,
                    onNavigationClick = onBack,
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                    isContentScrolled = isContentScrolled,
                    bottomContent = bottomContent,
                )
            },
            bottomBar = bottomBar,
            content = { padding ->
                Box(Modifier.fillMaxSize().captureVeneraBackdrop(backdrop)) {
                    content(padding)
                }
            },
        )
    }
}

@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String? = null,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        InfiniteProgressIndicator(size = 36.dp)
        Text(
            text = message ?: stringResource(Res.string.loading),
            modifier = Modifier.padding(top = 16.dp),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
fun ComicGridSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 12,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    displayMode: String? = null,
) {
    val settings by LocalAppContainer.current.settingsStore.settings
        .collectAsState()
    val transition = rememberInfiniteTransition(label = "comic-grid-skeleton")
    val alpha by
        transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.86f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 760),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "comic-grid-skeleton-alpha",
        )
    val placeholderColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.1f * alpha)
    val resolvedDisplayMode = displayMode ?: settings.comicDisplayMode
    val detailed = resolvedDisplayMode == "detailed"
    val minimumWidth = comicGridMinimumWidth(resolvedDisplayMode, settings.comicTileScale)
    val detailedCoverWidth = comicDetailedCoverWidth(settings.comicTileScale).dp
    val detailedCardHeight = (detailedCoverWidth.value / COMIC_COVER_ASPECT_RATIO + 16).dp
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minimumWidth.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(if (detailed) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (detailed) 8.dp else 16.dp),
        userScrollEnabled = false,
    ) {
        items(itemCount) {
            if (detailed) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(detailedCardHeight)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .width(detailedCoverWidth)
                                .aspectRatio(COMIC_COVER_ASPECT_RATIO)
                                .clip(RoundedCornerShape(10.dp))
                                .background(placeholderColor),
                    )
                    Column(
                        modifier = Modifier.fillMaxHeight().weight(1f).padding(start = 10.dp, end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(0.86f)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(placeholderColor),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        repeat(2) { index ->
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth(if (index == 0) 0.72f else 0.54f)
                                        .height(if (index == 0) 12.dp else 10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(placeholderColor),
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(COMIC_COVER_RADIUS))
                                .fillMaxWidth()
                                .aspectRatio(COMIC_COVER_ASPECT_RATIO)
                                .background(placeholderColor),
                    )
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.78f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(placeholderColor),
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreSectionsSkeleton(
    modifier: Modifier = Modifier,
    sectionCount: Int = 3,
    itemCountPerSection: Int = 4,
    contentPadding: PaddingValues = PaddingValues(16.dp),
) {
    val settings by LocalAppContainer.current.settingsStore.settings
        .collectAsState()
    val transition = rememberInfiniteTransition(label = "explore-sections-skeleton")
    val alpha by
        transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.86f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 760),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "explore-sections-skeleton-alpha",
        )
    val placeholderColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.1f * alpha)
    val cardWidth = comicCardCompactWidth(settings.comicTileScale)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportItemCount =
            ceil((maxWidth.value + 10F) / (cardWidth.value + 10F))
                .toInt()
                .coerceAtLeast(itemCountPerSection)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding.withRootNavigationBottomPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
        ) {
            repeat(sectionCount) { sectionIndex ->
                item(key = "explore-skeleton-title:$sectionIndex") {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.34f)
                                .height(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(placeholderColor),
                    )
                }
                item(key = "explore-skeleton-row:$sectionIndex") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        userScrollEnabled = false,
                    ) {
                        items(viewportItemCount) {
                            Box(
                                modifier =
                                    Modifier
                                        .width(cardWidth)
                                        .aspectRatio(COMIC_COVER_ASPECT_RATIO)
                                        .clip(RoundedCornerShape(COMIC_COVER_RADIUS))
                                        .background(placeholderColor),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GroupedListSkeleton(
    modifier: Modifier = Modifier,
    groupCount: Int = 4,
) {
    val transition = rememberInfiniteTransition(label = "grouped-list-skeleton")
    val alpha by
        transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.86f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 760),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "grouped-list-skeleton-alpha",
        )
    val placeholderColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.1f * alpha)
    val contentPadding = PaddingValues(16.dp).withRootNavigationBottomPadding()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        repeat(groupCount) {
            item {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(0.28f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(placeholderColor),
                )
            }
            repeat(2) {
                item {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(placeholderColor),
                    )
                }
            }
        }
    }
}

@Composable
fun ComicDetailsSkeleton(
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    val transition = rememberInfiniteTransition(label = "comic-details-skeleton")
    val alpha by
        transition.animateFloat(
            initialValue = 0.42F,
            targetValue = 0.86F,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 760),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "comic-details-skeleton-alpha",
        )
    val placeholderColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.1F * alpha)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
    ) {
        item {
            if (header != null) {
                header()
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier =
                            Modifier
                                .width(116.dp)
                                .height(168.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(placeholderColor),
                    )
                    Column(
                        modifier = Modifier.weight(1F),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(0.72F)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(placeholderColor),
                        )
                        repeat(4) { index ->
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth(if (index == 3) 0.64F else 1F)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(placeholderColor),
                            )
                        }
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                repeat(5) {
                    Box(
                        modifier =
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(placeholderColor),
                    )
                }
            }
        }
        repeat(4) {
            item {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(placeholderColor),
                )
            }
        }
    }
}

@Composable
fun MessageState(
    title: String,
    modifier: Modifier = Modifier,
    message: String = "",
    action: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier.fillMaxSize().padding(24.dp).then(
                    if (constraints.hasBoundedHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                modifier = Modifier.widthIn(max = 480.dp),
                style = MiuixTheme.textStyles.title4,
                textAlign = TextAlign.Center,
            )
            if (message.isNotBlank()) {
                Text(
                    text = message,
                    modifier = Modifier.widthIn(max = 480.dp).padding(top = 8.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                    textAlign = TextAlign.Center,
                )
            }
            if (action != null) Box(modifier = Modifier.padding(top = 16.dp)) { action() }
        }
    }
}

@Composable
fun ComicGrid(
    comics: List<Comic>,
    onComicClick: (Comic) -> Unit,
    modifier: Modifier = Modifier,
    onOpenComic: ((Comic) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    selectedKeys: Set<Pair<String, String>> = emptySet(),
    groupForComic: ((Comic) -> String?)? = null,
    loadingMore: Boolean = false,
    onLoadMore: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    onHeaderVisibilityChanged: ((Boolean) -> Unit)? = null,
    onComicLongClick: ((Comic) -> Unit)? = null,
    sections: List<ComicGridSection>? = null,
    state: LazyGridState = rememberLazyGridState(),
    knownFavoriteKeys: Set<Pair<String, String>>? = null,
    showFavoriteBadge: Boolean = true,
    emptyTitle: String? = null,
    displayMode: String? = null,
    hideBlockedTags: Boolean = false,
) {
    val container = LocalAppContainer.current
    val settings by container.settingsStore.settings.collectAsState()
    val blockedTags = if (hideBlockedTags) settings.blockedTags else emptyList()
    val storedFavoriteKeys =
        if (showFavoriteBadge && knownFavoriteKeys == null && settings.showFavoriteStatusOnTile) {
            container.database.favorites.itemKeys
                .collectAsState(emptySet())
                .value
        } else {
            emptySet()
        }
    val favoriteKeys = knownFavoriteKeys ?: storedFavoriteKeys
    val visibleComics =
        remember(comics, settings.blockedWords, blockedTags) {
            comics
                .filterNot { comic -> comic.isBlockedBy(settings.blockedWords) }
                .withoutBlockedTags(blockedTags)
        }
    val visibleSections =
        remember(sections, settings.blockedWords, blockedTags) {
            sections?.map { section ->
                section.copy(
                    comics =
                        section.comics
                            .filterNot { comic -> comic.isBlockedBy(settings.blockedWords) }
                            .withoutBlockedTags(blockedTags),
                )
            }
        }
    val hasNoContent = visibleSections == null && visibleComics.isEmpty()
    if (hasNoContent && header == null) {
        LaunchedEffect(onHeaderVisibilityChanged != null) {
            onHeaderVisibilityChanged?.invoke(false)
        }
        val latestLoadMore by rememberUpdatedState(onLoadMore)
        val latestLoading by rememberUpdatedState(loadingMore)
        LaunchedEffect(onLoadMore != null) {
            if (comics.isEmpty() || onLoadMore == null) return@LaunchedEffect
            snapshotFlow { !latestLoading }
                .first { ready -> ready }
            latestLoadMore?.invoke()
        }
        MessageState(title = stringResource(Res.string.no_content), modifier = modifier)
        return
    }
    val resolvedDisplayMode = displayMode ?: settings.comicDisplayMode
    val detailed = resolvedDisplayMode == "detailed"
    val minimumWidth = comicGridMinimumWidth(resolvedDisplayMode, settings.comicTileScale)
    val visibleComicGroups =
        remember(visibleComics, groupForComic) {
            groupForComic?.let { grouping -> visibleComics.groupBy(grouping) }
        }
    val paginationItemCount =
        (if (header != null) 1 else 0) +
            when {
                hasNoContent -> {
                    1
                }

                visibleSections != null -> {
                    visibleSections.sumOf { section ->
                        1 +
                            if (section.comics.isEmpty()) {
                                if (section.emptyTitle == null) 0 else 1
                            } else {
                                section.comics.size
                            }
                    }
                }

                visibleComicGroups != null -> {
                    visibleComicGroups.entries.sumOf { (label, groupedComics) ->
                        groupedComics.size + if (label.isNullOrBlank()) 0 else 1
                    }
                }

                else -> {
                    visibleComics.size
                }
            }
    val latestLoadMore by rememberUpdatedState(onLoadMore)
    val latestLoading by rememberUpdatedState(loadingMore)
    val latestHeaderVisibilityChanged by rememberUpdatedState(onHeaderVisibilityChanged)
    LaunchedEffect(state, header != null, onHeaderVisibilityChanged != null) {
        if (header == null) {
            latestHeaderVisibilityChanged?.invoke(false)
            return@LaunchedEffect
        }
        snapshotFlow {
            val layout = state.layoutInfo
            layout.totalItemsCount == 0 ||
                layout.visibleItemsInfo.any { item -> item.key == "comic-grid-header" }
        }.distinctUntilChanged()
            .collect { visible -> latestHeaderVisibilityChanged?.invoke(visible) }
    }
    LaunchedEffect(state, paginationItemCount, onLoadMore != null) {
        if (onLoadMore == null) return@LaunchedEffect
        snapshotFlow {
            if (latestLoading) {
                false
            } else {
                val layout = state.layoutInfo
                val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                isNearPaginationEnd(
                    contentItemCount = paginationItemCount,
                    lastVisibleItemIndex = lastVisible,
                    prefetchDistance = 4,
                )
            }
        }.first { nearEnd -> nearEnd }
        latestLoadMore?.invoke()
    }
    val resolvedContentPadding = contentPadding.withRootNavigationBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minimumWidth.dp),
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = resolvedContentPadding,
        horizontalArrangement = Arrangement.spacedBy(if (detailed) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (detailed) 8.dp else 16.dp),
    ) {
        if (header != null) {
            item(
                key = "comic-grid-header",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                header()
            }
        }
        if (hasNoContent) {
            item(
                key = "comic-grid-empty",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                MessageState(
                    title = emptyTitle ?: stringResource(Res.string.no_content),
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                )
            }
        } else if (visibleSections != null) {
            visibleSections.forEach { section ->
                item(
                    key = "section:${section.key}",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    SectionTitle(section.title)
                }
                if (section.comics.isEmpty()) {
                    section.emptyTitle?.let { emptyTitle ->
                        item(
                            key = "section-empty:${section.key}",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            Text(
                                text = emptyTitle,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                } else {
                    items(
                        section.comics,
                        key = { comic -> "${section.key}:${comic.sourceKey}:${comic.id}" },
                    ) { comic ->
                        val key = comic.id to comic.sourceKey
                        ComicCard(
                            comic = comic,
                            onClick = { onComicClick(comic) },
                            onOpenDetails = { (onOpenComic ?: onComicClick)(comic) },
                            displayMode = resolvedDisplayMode,
                            scale = settings.comicTileScale,
                            isFavorite =
                                showFavoriteBadge && settings.showFavoriteStatusOnTile && key in favoriteKeys,
                            selected = key in selectedKeys,
                            onLongPress = onComicLongClick?.let { callback -> { callback(comic) } },
                            sharedElementScope = section.sharedElementScopeForComic?.invoke(comic),
                        )
                    }
                }
            }
        } else if (groupForComic == null) {
            items(visibleComics, key = { comic -> "${comic.sourceKey}:${comic.id}" }) { comic ->
                val key = comic.id to comic.sourceKey
                ComicCard(
                    comic = comic,
                    onClick = { onComicClick(comic) },
                    onOpenDetails = { (onOpenComic ?: onComicClick)(comic) },
                    displayMode = resolvedDisplayMode,
                    scale = settings.comicTileScale,
                    isFavorite = showFavoriteBadge && settings.showFavoriteStatusOnTile && key in favoriteKeys,
                    selected = key in selectedKeys,
                    onLongPress = onComicLongClick?.let { callback -> { callback(comic) } },
                )
            }
        } else {
            visibleComicGroups.orEmpty().forEach { (label, groupedComics) ->
                if (!label.isNullOrBlank()) {
                    item(
                        key = "group:$label",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        SectionTitle(label)
                    }
                }
                items(groupedComics, key = { comic -> "${comic.sourceKey}:${comic.id}" }) { comic ->
                    val key = comic.id to comic.sourceKey
                    ComicCard(
                        comic = comic,
                        onClick = { onComicClick(comic) },
                        onOpenDetails = { (onOpenComic ?: onComicClick)(comic) },
                        displayMode = resolvedDisplayMode,
                        scale = settings.comicTileScale,
                        isFavorite = showFavoriteBadge && settings.showFavoriteStatusOnTile && key in favoriteKeys,
                        selected = key in selectedKeys,
                        onLongPress = onComicLongClick?.let { callback -> { callback(comic) } },
                    )
                }
            }
        }
        if (loadingMore) {
            item(
                key = "comic-grid-loading-more",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    InfiniteProgressIndicator(size = 24.dp)
                }
            }
        }
    }
}

internal fun isNearPaginationEnd(
    contentItemCount: Int,
    lastVisibleItemIndex: Int,
    prefetchDistance: Int,
): Boolean =
    contentItemCount > 0 &&
        lastVisibleItemIndex >= contentItemCount - prefetchDistance.coerceAtLeast(1)

data class ComicGridSection(
    val key: String,
    val title: String,
    val comics: List<Comic>,
    val emptyTitle: String? = null,
    val sharedElementScopeForComic: ((Comic) -> String?)? = null,
)

/**
 * The cover is the card in brief mode, so a grid reads as a shelf instead of a stack of panels.
 * [caption] replaces the subtitle, and [readingProgress] draws a bar along the cover's lower edge.
 */
@Composable
fun ComicCard(
    comic: Comic,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDetails: () -> Unit = onClick,
    displayMode: String = "brief",
    scale: Double = 1.0,
    isFavorite: Boolean = false,
    selected: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    sharedElementScope: String? = null,
    caption: String? = null,
    readingProgress: Float? = null,
) {
    var showActions by remember(comic.id, comic.sourceKey) { mutableStateOf(false) }
    var actionsMounted by remember(comic.id, comic.sourceKey) { mutableStateOf(false) }
    val actionScope = rememberCoroutineScope()
    val resolvedScale = scale.coerceIn(0.5, 1.5)
    val detailedCoverWidth = comicDetailedCoverWidth(resolvedScale).dp
    val detailedCardHeight = (detailedCoverWidth.value / COMIC_COVER_ASPECT_RATIO + 20).dp
    Box(modifier = modifier.fillMaxWidth()) {
        if (displayMode == "detailed") {
            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .semantics { this.selected = selected }
                        .onSecondaryClick { showActions = true },
                onClick = onClick,
                onLongPress = onLongPress ?: { showActions = true },
                insideMargin = PaddingValues(0.dp),
                pressFeedbackType = PressFeedbackType.Sink,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(detailedCardHeight).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComicCover(
                        comic = comic,
                        isFavorite = isFavorite,
                        selected = selected,
                        modifier =
                            Modifier
                                .width(detailedCoverWidth)
                                .aspectRatio(COMIC_COVER_ASPECT_RATIO),
                        readingProgress = readingProgress,
                        sharedElementScope = sharedElementScope,
                    )
                    ComicDescription(
                        comic = comic,
                        modifier = Modifier.fillMaxHeight().weight(1F).padding(start = 12.dp, end = 4.dp),
                        sharedElementScope = sharedElementScope,
                    )
                }
            }
        } else {
            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .semantics { this.selected = selected }
                        .onSecondaryClick { showActions = true },
                cornerRadius = COMIC_COVER_RADIUS,
                colors = CardDefaults.defaultColors(color = Color.Transparent),
                onClick = onClick,
                onLongPress = onLongPress ?: { showActions = true },
                insideMargin = PaddingValues(0.dp),
                pressFeedbackType = PressFeedbackType.Sink,
            ) {
                ComicCover(
                    comic = comic,
                    isFavorite = isFavorite,
                    selected = selected,
                    modifier = Modifier.fillMaxWidth().aspectRatio(COMIC_COVER_ASPECT_RATIO),
                    showMetadata = true,
                    readingProgress = readingProgress,
                    sharedElementScope = sharedElementScope,
                )
                ComicCaption(
                    title = comic.title,
                    caption = caption ?: comic.subtitle,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
        if (showActions || actionsMounted) {
            LaunchedEffect(showActions) {
                if (showActions) {
                    actionsMounted = true
                } else {
                    awaitFrames(COMIC_ACTIONS_EXIT_MILLIS)
                    actionsMounted = false
                }
            }
            ComicActionsMenu(
                comic = comic,
                show = showActions,
                onOpenDetails = onOpenDetails,
                onDismiss = { showActions = false },
                actionScope = actionScope,
            )
        }
    }
}

@Composable
private fun ComicCaption(
    title: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title.normalizedCardText(),
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (caption.isNotBlank()) {
            Text(
                text = caption.normalizedCardText(),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComicCover(
    comic: Comic,
    isFavorite: Boolean,
    modifier: Modifier,
    selected: Boolean = false,
    showMetadata: Boolean = false,
    readingProgress: Float? = null,
    sharedElementScope: String?,
) {
    val metadata = remember(comic.maxPage, comic.language) { comic.coverMetadata() }
    val shape = RoundedCornerShape(COMIC_COVER_RADIUS)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
    ) {
        AppImage(
            model = comic.cover,
            sourceKey = comic.sourceKey,
            comicId = comic.id,
            contentDescription = comic.title,
            modifier =
                Modifier
                    .fillMaxSize()
                    .sharedComicCoverElement(comicCoverSharedKey(comic.key, sharedElementScope)),
            contentScale = ContentScale.Crop,
        )
        if (isFavorite) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(20.dp)
                        .background(COMIC_COVER_BADGE_COLOR, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = VeneraIcons.Favorites.filled,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = Color.White,
                )
            }
        }
        if (showMetadata && metadata.isNotBlank()) {
            Text(
                text = metadata,
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(COMIC_COVER_BADGE_COLOR, RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MiuixTheme.textStyles.footnote2,
            )
        }
        readingProgress?.let { progress ->
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.35F)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0F, 1F))
                            .fillMaxHeight()
                            .background(MiuixTheme.colorScheme.primary),
                )
            }
        }
        if (selected) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.22F))
                        .border(2.dp, MiuixTheme.colorScheme.primary, shape),
            )
            Checkbox(
                state = ToggleableState.On,
                onClick = null,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp),
            )
        }
    }
}

@Composable
private fun ComicActionsMenu(
    comic: Comic,
    show: Boolean,
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
    actionScope: CoroutineScope,
) {
    val container = LocalAppContainer.current
    val folders by container.database.favorites.folders
        .collectAsState(emptyList())
    val isReadLater by key(container.database, comic.key) {
        remember { container.database.readLater.observeContains(comic.id, comic.sourceKey) }
            .collectAsState(false)
    }
    val containingFolders by key(container.database, comic.key) {
        remember { container.database.favorites.observeFoldersContaining(comic.id, comic.sourceKey) }
            .collectAsState(emptySet())
    }
    val settings by container.settingsStore.settings.collectAsState()
    val defaultFolderName = stringResource(Res.string.default)
    var page by remember(comic.id, comic.sourceKey) { mutableStateOf(ComicActionPage.Actions) }
    var blockedWords by remember(comic.id, comic.sourceKey) { mutableStateOf<Set<String>>(emptySet()) }

    fun dismissAnd(action: () -> Unit) {
        onDismiss()
        action()
    }

    fun addToFolder(folder: String) {
        container.database.favorites.addAt(
            comic.toFavoriteItem(folder, container.contentLocalization.authorNamespaces()),
            settings.newFavoriteAddTo,
        )
    }

    if (page == ComicActionPage.Block) {
        AppDialog(
            show = show,
            title = stringResource(Res.string.block),
            summary = comic.title,
            onDismissRequest = onDismiss,
            dismissText = stringResource(Res.string.cancel),
            confirmText = stringResource(Res.string.block),
            confirmEnabled = blockedWords.isNotEmpty(),
            onConfirm = {
                val selected = blockedWords
                onDismiss()
                actionScope.launch {
                    container.settingsStore.update { current ->
                        current.copy(blockedWords = (current.blockedWords + selected).distinct())
                    }
                }
            },
        ) {
            comicBlockCandidates(comic).forEach { word ->
                CheckboxPreference(
                    checked = word in blockedWords,
                    onCheckedChange = { checked ->
                        blockedWords = if (checked) blockedWords + word else blockedWords - word
                    },
                    title = word,
                )
            }
        }
    } else {
        val entries =
            if (page == ComicActionPage.Actions) {
                listOf(
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.details),
                                    icon = MiuixIcons.Symbol.Info.vector,
                                    onClick = { dismissAnd(onOpenDetails) },
                                ),
                                appMenuItem(
                                    text = stringResource(Res.string.copy_title),
                                    icon = MiuixIcons.Symbol.Copy.vector,
                                    onClick = {
                                        dismissAnd {
                                            actionScope.launch {
                                                container.platformServices.writeClipboardText(
                                                    comic.title,
                                                )
                                            }
                                        }
                                    },
                                ),
                            ),
                    ),
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.add_to_favorites),
                                    icon = MiuixIcons.Symbol.Favorites.vector,
                                    onClick = { page = ComicActionPage.Favorites },
                                ),
                                appMenuItem(
                                    text = localizedString(if (isReadLater) "Remove from Read Later" else "Read Later"),
                                    icon = VeneraIcons.ReadLater.forState(isReadLater),
                                    selected = isReadLater,
                                    onClick = {
                                        dismissAnd {
                                            if (isReadLater) {
                                                container.database.readLater.remove(comic.id, comic.sourceKey)
                                            } else {
                                                container.database.readLater.put(comic.toReadLaterItem())
                                            }
                                        }
                                    },
                                ),
                            ),
                    ),
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.block),
                                    icon = MiuixIcons.Symbol.Blocklist.vector,
                                    onClick = { page = ComicActionPage.Block },
                                ),
                            ),
                    ),
                )
            } else {
                listOf(
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.back),
                                    icon = MiuixIcons.Symbol.Back.vector,
                                    onClick = { page = ComicActionPage.Actions },
                                ),
                            ),
                    ),
                    DropdownEntry(
                        items =
                            if (folders.isEmpty()) {
                                listOf(
                                    appMenuItem(
                                        text = defaultFolderName,
                                        icon = MiuixIcons.Symbol.Folder.vector,
                                        summary = stringResource(Res.string.add_to_default_favorite_folder),
                                        onClick = {
                                            container.database.favorites.createFolder(defaultFolderName)
                                            addToFolder(defaultFolderName)
                                            if (settings.autoCloseFavoritePanel) onDismiss()
                                        },
                                    ),
                                )
                            } else {
                                folders.map { folder ->
                                    val selected = folder.name in containingFolders
                                    appMenuItem(
                                        text = folder.name,
                                        icon = MiuixIcons.Symbol.Folder.vector,
                                        summary = stringResource(Res.string.count_comics, folder.itemCount),
                                        selected = selected,
                                        onClick = {
                                            if (selected) {
                                                container.database.favorites.remove(
                                                    folder.name,
                                                    comic.id,
                                                    comic.sourceKey,
                                                )
                                            } else {
                                                addToFolder(folder.name)
                                            }
                                            if (settings.autoCloseFavoritePanel) onDismiss()
                                        },
                                    )
                                }
                            },
                    ),
                )
            }
        AppMenuPopup(
            entries = entries,
            show = show,
            onDismiss = onDismiss,
            collapseOnSelection = false,
        )
    }
}

internal fun comicBlockCandidates(comic: Comic): List<String> =
    buildList {
        addAll(splitComicTitle(comic.title))
        comic.subtitle
            .trim()
            .takeIf(String::isNotEmpty)
            ?.let(::add)
        addAll(comic.tags)
    }.map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()

internal fun Comic.isBlockedBy(words: List<String>): Boolean =
    words.any { word ->
        word.isNotBlank() &&
            (
                title.contains(word, ignoreCase = true) ||
                    subtitle.contains(word, ignoreCase = true) ||
                    description.contains(word, ignoreCase = true) ||
                    tags.any { tag -> tag.contains(word, ignoreCase = true) }
            )
    }

private fun splitComicTitle(title: String): List<String> {
    val words = mutableListOf<String>()
    val buffer = StringBuilder()
    var openingBracket: Char? = null

    fun flush() {
        buffer
            .toString()
            .trim()
            .takeIf(String::isNotEmpty)
            ?.let(words::add)
        buffer.clear()
    }

    title.forEach { character ->
        when {
            character in "[(" && openingBracket == null -> {
                flush()
                openingBracket = character
            }

            (openingBracket == '[' && character == ']') ||
                (openingBracket == '(' && character == ')') -> {
                flush()
                openingBracket = null
            }

            character == ',' && openingBracket == null -> {
                flush()
            }

            else -> {
                buffer.append(character)
            }
        }
    }
    flush()
    return words.distinct()
}

private fun Comic.toFavoriteItem(
    folder: String,
    authorNamespaces: Set<String>,
): FavoriteItem {
    val timestamp = Clock.System.now().toEpochMilliseconds()
    val author =
        tags.firstNotNullOfOrNull { tag ->
            val separator = tag.indexOf(':')
            if (separator <= 0 || tag.substring(0, separator).lowercase() !in authorNamespaces) {
                null
            } else {
                tag.substring(separator + 1).trim().takeIf(String::isNotEmpty)
            }
        }
    return FavoriteItem(
        folderName = folder,
        comicId = id,
        sourceKey = sourceKey,
        title = title,
        cover = cover,
        subtitle = subtitle,
        author = author,
        tags = tags,
        createdAt = timestamp,
        displayOrder = timestamp,
    )
}

private fun Comic.toReadLaterItem(): ReadLaterItem =
    ReadLaterItem(
        comicId = id,
        sourceKey = sourceKey,
        title = title,
        cover = cover,
        subtitle = subtitle,
        addedAt = Clock.System.now().toEpochMilliseconds(),
    )

internal fun Modifier.onSecondaryClick(onClick: () -> Unit): Modifier =
    pointerInput(onClick) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { change -> change.consume() }
                    onClick()
                }
            }
        }
    }

private enum class ComicActionPage {
    Actions,
    Favorites,
    Block,
}

@Composable
private fun ComicDescription(
    comic: Comic,
    modifier: Modifier,
    sharedElementScope: String?,
) {
    val title = remember(comic.title) { comic.title.normalizedCardText() }
    val supportingText =
        remember(comic.subtitle, comic.tags, comic.description) {
            comic.supportingText()
        }
    val metadata =
        remember(comic.stars, comic.language, comic.maxPage) {
            comic.cardMetadata()
        }
    Column(modifier = modifier) {
        Text(
            text = title,
            modifier = Modifier.sharedComicElement(comicTitleSharedKey(comic.key, sharedElementScope)),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (supportingText.isNotBlank()) {
            Text(
                text = supportingText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
        if (metadata.isNotBlank()) {
            Text(
                text = metadata,
                modifier = Modifier.padding(top = 2.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote2,
            )
        }
    }
}

private fun String.normalizedCardText(): String =
    lineSequence()
        .joinToString(" ") { line -> line.trim() }
        .trim()

private fun Comic.supportingText(): String {
    val normalizedSubtitle = subtitle.normalizedCardText()
    val normalizedTags =
        tags
            .asSequence()
            .map(String::normalizedCardText)
            .filter(String::isNotBlank)
            .filterNot { tag -> tag.equals(normalizedSubtitle, ignoreCase = true) }
            .distinct()
            .take(if (normalizedSubtitle.isBlank()) 3 else 2)
            .toList()
    return buildList {
        if (normalizedSubtitle.isNotBlank()) add(normalizedSubtitle)
        addAll(normalizedTags)
    }.joinToString(" · ").ifBlank { description.normalizedCardText() }
}

private fun Comic.cardMetadata(): String =
    buildList {
        stars?.takeIf { rating -> rating > 0.0 }?.let { rating ->
            add("★ ${rating.toString().removeSuffix(".0")}")
        }
        language?.normalizedCardText()?.takeIf(String::isNotBlank)?.let(::add)
        maxPage?.takeIf { pages -> pages > 0 }?.let { pages -> add("${pages}P") }
    }.joinToString(" · ")

private fun Comic.coverMetadata(): String =
    maxPage?.takeIf { pages -> pages > 0 }?.let { pages -> "${pages}P" }
        ?: language?.normalizedCardText().orEmpty()

@Composable
fun AppImage(
    model: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    sourceKey: String? = null,
    comicId: String? = null,
    chapterId: String? = null,
    page: Int = 0,
    onIntrinsicSizeAvailable: ((width: Int, height: Int) -> Unit)? = null,
    onError: ((Throwable) -> Unit)? = null,
    showLoadingPlaceholder: Boolean = true,
    onLoadingChanged: ((Boolean) -> Unit)? = null,
) {
    val container = LocalAppContainer.current
    val logicalSourceKey = sourceKey.orEmpty()
    val virtualImage = isVirtualComicImage(logicalSourceKey, model)
    val needsSourceService = virtualImage || (logicalSourceKey.isNotBlank() && logicalSourceKey != "local")
    // Ordinary covers and local files have no processing settings to observe.
    val settings =
        if (virtualImage || (needsSourceService && comicId != null && chapterId != null)) {
            container.settingsStore.settings
                .collectAsState()
                .value
        } else {
            null
        }
    val imageSourceService = if (needsSourceService) container.sourceService else null
    val sources =
        if (imageSourceService != null) {
            val current by imageSourceService.sources.collectAsState()
            current
        } else {
            emptyList()
        }
    // The definition is a validation dependency only. Original image identity remains the cache key.
    val collectionDefinitions = if (virtualImage) settings?.comicCollections.orEmpty() else emptyList()
    val activeScript = settings?.customImageProcessing?.takeIf { settings.enableCustomImageProcessing }
    var resolutionRevision by remember(
        model,
        sourceKey,
        comicId,
        chapterId,
        page,
        collectionDefinitions,
        sources,
        activeScript,
    ) {
        mutableIntStateOf(0)
    }
    val originResult =
        remember(
            imageSourceService,
            logicalSourceKey,
            model,
            comicId,
            chapterId,
            collectionDefinitions,
            sources,
            resolutionRevision,
        ) {
            imageSourceService?.resolveImageRequest(logicalSourceKey, model, comicId, chapterId)
                ?: AppResult.Success(ResolvedComicImage(logicalSourceKey, model, comicId, chapterId))
        }
    val origin = originResult.getOrNull()
    val originalModel = origin?.imageKey ?: model
    val cropRequest = remember(originalModel) { originalModel.parseCropRequest() }
    val imageModel = cropRequest?.url ?: originalModel
    val imageSourceKey = origin?.sourceKey ?: logicalSourceKey
    val imageComicId = if (origin != null) origin.comicId else comicId
    val imageChapterId = if (origin != null) origin.chapterId else chapterId
    val requiresResolution =
        virtualImage ||
            (imageModel.isNotBlank() && imageSourceKey.isNotBlank() && imageSourceKey != "local")
    val sourceVersion =
        if (requiresResolution) {
            origin?.sourceVersion ?: sources
                .firstOrNull { source -> source.key == imageSourceKey }
                ?.version
                .orEmpty()
        } else {
            ""
        }
    val customProcessingScript = activeScript.takeIf { imageComicId != null && imageChapterId != null }
    val processingVariant =
        remember(imageComicId, imageChapterId, customProcessingScript) {
            when {
                imageComicId == null || imageChapterId == null -> "thumbnail"
                customProcessingScript == null -> "disabled"
                else -> customProcessingScript.encodeUtf8().sha256().hex()
            }
        }
    val resolutionKey =
        remember(
            container,
            imageSourceKey,
            imageModel,
            imageComicId,
            imageChapterId,
            page,
            sourceVersion,
            processingVariant,
        ) {
            if (!requiresResolution) return@remember imageModel
            imageResolutionKey(
                container.platformServices.paths.cacheDirectory
                    .toString(),
                imageSourceKey,
                imageModel,
                imageComicId,
                imageChapterId,
                page,
                sourceVersion,
                processingVariant,
            )
        }
    var imageLoading by remember(resolutionKey, collectionDefinitions, resolutionRevision) { mutableStateOf(true) }
    val latestOnError by rememberUpdatedState(onError)
    var resolvedModel by remember(resolutionKey, collectionDefinitions, originResult, resolutionRevision) {
        mutableStateOf(
            if (originResult is AppResult.Failure) {
                null
            } else if (requiresResolution) {
                // Never stat a file on the composition thread for a memory hit. A file evicted
                // before Coil can open it is resolved again once by handleResolvedImageError.
                RESOLVED_IMAGE_MODELS.get(resolutionKey, Clock.System.now().toEpochMilliseconds())
            } else {
                imageModel
            },
        )
    }
    if (onLoadingChanged != null) {
        val latestOnLoadingChanged by rememberUpdatedState(onLoadingChanged)
        LaunchedEffect(resolutionKey, imageLoading) {
            latestOnLoadingChanged(imageLoading)
        }
    }
    val finalModel = resolvedModel
    if (finalModel == null) {
        LaunchedEffect(resolutionKey, collectionDefinitions, originResult, resolutionRevision) {
            if (originResult is AppResult.Failure) {
                imageLoading = false
                latestOnError?.invoke(originResult.throwable ?: IllegalStateException(originResult.message))
                return@LaunchedEffect
            }
            val result =
                if (imageComicId != null && imageChapterId != null) {
                    container.imageRepository.loadReaderImage(
                        imageSourceKey,
                        imageModel,
                        imageComicId,
                        imageChapterId,
                        page,
                    )
                } else {
                    container.imageRepository.loadThumbnail(imageSourceKey, imageModel, imageComicId)
                }
            // A collection can change before Compose observes the edit, even after a cache hit.
            val currentOrigin =
                if (virtualImage && result is AppResult.Success) {
                    imageSourceService?.resolveImageRequest(logicalSourceKey, model, comicId, chapterId)
                } else {
                    originResult
                }
            val stillValid = !virtualImage || (currentOrigin is AppResult.Success && currentOrigin.value == origin)
            val loaded = result.getOrNull().takeIf { stillValid }
            if (loaded != null) {
                RESOLVED_IMAGE_MODELS.put(
                    key = resolutionKey,
                    value = loaded,
                    nowMillis = Clock.System.now().toEpochMilliseconds(),
                )
            }
            resolvedModel = loaded ?: imageModel.takeUnless { virtualImage }
            if (loaded == null && virtualImage) {
                imageLoading = false
                val failure = (currentOrigin as? AppResult.Failure) ?: (result as? AppResult.Failure)
                latestOnError?.invoke(
                    failure?.throwable
                        ?: IllegalStateException(failure?.message ?: "Collection image changed while loading"),
                )
            }
        }
        Box(
            modifier =
                if (showLoadingPlaceholder) {
                    modifier.background(MiuixTheme.colorScheme.surfaceContainer)
                } else {
                    modifier
                },
        )
        return
    }
    val handleResolvedImageError: (Throwable) -> Unit = { throwable ->
        val cachedPathMissing =
            requiresResolution && finalModel != imageModel &&
                runCatching { !container.fileSystem.exists(finalModel.toPath()) }.getOrDefault(true)
        if (cachedPathMissing) RESOLVED_IMAGE_MODELS.remove(resolutionKey, finalModel)
        if (cachedPathMissing && resolutionRevision == 0) {
            resolvedModel = null
            resolutionRevision++
            imageLoading = true
        } else {
            imageLoading = false
            latestOnError?.invoke(throwable)
        }
    }
    if (cropRequest == null) {
        AsyncImage(
            model = finalModel,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            onLoading = { imageLoading = true },
            onSuccess = { state ->
                imageLoading = false
                onIntrinsicSizeAvailable?.invoke(state.result.image.width, state.result.image.height)
            },
            onError = { state -> handleResolvedImageError(state.result.throwable) },
        )
    } else {
        CroppedAsyncImage(
            model = finalModel,
            contentDescription = contentDescription,
            crop = cropRequest.crop,
            modifier = modifier,
            onIntrinsicSizeAvailable = onIntrinsicSizeAvailable,
            onError = handleResolvedImageError,
            onLoading = { imageLoading = true },
            onSuccess = { imageLoading = false },
        )
    }
}

internal fun imageResolutionKey(
    cacheDirectory: String,
    sourceKey: String,
    imageModel: String,
    comicId: String?,
    chapterId: String?,
    page: Int,
    sourceVersion: String,
    processingVariant: String,
): String =
    listOf(cacheDirectory, sourceKey, imageModel, comicId, chapterId, page.toString(), sourceVersion, processingVariant)
        .joinToString(separator = "") { value -> if (value == null) "-1:" else "${value.length}:$value" }
        .encodeUtf8()
        .sha256()
        .hex()

internal class ResolvedImageModelCache(
    private val maxSize: Int,
    private val ttlMillis: Long,
) {
    private data class Entry(
        val value: String,
        val cachedAtMillis: Long,
    )

    private val lock = Any()
    private val values = linkedMapOf<String, Entry>()

    fun get(
        key: String,
        nowMillis: Long,
    ): String? =
        synchronized(lock) {
            val entry = values.remove(key) ?: return@synchronized null
            val age = nowMillis - entry.cachedAtMillis
            if (age < 0L || age > ttlMillis.coerceAtLeast(0L)) {
                return@synchronized null
            }
            values[key] = entry
            entry.value
        }

    fun put(
        key: String,
        value: String,
        nowMillis: Long,
    ) {
        synchronized(lock) {
            values.remove(key)
            values[key] = Entry(value, nowMillis)
            while (values.size > maxSize.coerceAtLeast(1)) {
                values.keys.firstOrNull()?.let(values::remove) ?: break
            }
        }
    }

    fun remove(
        key: String,
        expectedValue: String,
    ) {
        synchronized(lock) {
            if (values[key]?.value == expectedValue) values.remove(key)
        }
    }

    fun clear() {
        synchronized(lock) { values.clear() }
    }
}

internal fun clearResolvedImageModels() = RESOLVED_IMAGE_MODELS.clear()

private val RESOLVED_IMAGE_MODELS =
    ResolvedImageModelCache(
        maxSize = MAX_RESOLVED_IMAGE_MODELS,
        ttlMillis = RESOLVED_IMAGE_MODEL_TTL_MILLIS,
    )
private const val MAX_RESOLVED_IMAGE_MODELS = 1_024
private const val RESOLVED_IMAGE_MODEL_TTL_MILLIS = 2L * 60L * 1_000L

@Composable
private fun CroppedAsyncImage(
    model: String,
    contentDescription: String?,
    crop: ImageCrop,
    modifier: Modifier,
    onIntrinsicSizeAvailable: ((width: Int, height: Int) -> Unit)?,
    onError: ((Throwable) -> Unit)?,
    onLoading: () -> Unit,
    onSuccess: () -> Unit,
) {
    var imageSize by remember(model) { mutableStateOf<Pair<Int, Int>?>(null) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.clipToBounds(), contentAlignment = Alignment.TopStart) {
        val size = imageSize
        if (size == null || maxWidth.value <= 0F || maxHeight.value <= 0F) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                onLoading = { onLoading() },
                onSuccess = { state ->
                    val loadedSize = state.result.image.width to state.result.image.height
                    imageSize = loadedSize
                    val visibleSize =
                        if (loadedSize.first > 0 && loadedSize.second > 0) {
                            crop.intrinsicSizeWithin(loadedSize.first, loadedSize.second)
                        } else {
                            loadedSize
                        }
                    visibleSize.let { (width, height) ->
                        onIntrinsicSizeAvailable?.invoke(width, height)
                    }
                },
                onError = { state -> onError?.invoke(state.result.throwable) },
            )
            return@BoxWithConstraints
        }

        val imageWidth = size.first.toFloat().coerceAtLeast(1F)
        val imageHeight = size.second.toFloat().coerceAtLeast(1F)
        val left = crop.x1.takeIf(Float::isFinite)?.coerceIn(0F, (imageWidth - 1F).coerceAtLeast(0F)) ?: 0F
        val top = crop.y1.takeIf(Float::isFinite)?.coerceIn(0F, (imageHeight - 1F).coerceAtLeast(0F)) ?: 0F
        val right = crop.x2?.takeIf(Float::isFinite)?.coerceIn(left + 1F, imageWidth) ?: imageWidth
        val bottom = crop.y2?.takeIf(Float::isFinite)?.coerceIn(top + 1F, imageHeight) ?: imageHeight
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val boxHeightPx = with(density) { maxHeight.toPx() }
        val scale = minOf(boxWidthPx / (right - left), boxHeightPx / (bottom - top))
        val renderedWidthPx = imageWidth * scale
        val renderedHeightPx = imageHeight * scale
        val offsetX = (boxWidthPx - (right - left) * scale) / 2F - left * scale
        val offsetY = (boxHeightPx - (bottom - top) * scale) / 2F - top * scale

        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier =
                Modifier
                    .offset { IntOffset(offsetX.toInt(), offsetY.toInt()) }
                    .size(
                        with(density) { renderedWidthPx.toDp() },
                        with(density) { renderedHeightPx.toDp() },
                    ),
            contentScale = ContentScale.FillBounds,
            onLoading = { onLoading() },
            onSuccess = { onSuccess() },
            onError = { state -> onError?.invoke(state.result.throwable) },
        )
    }
}

private data class ImageCrop(
    val x1: Float = 0F,
    val y1: Float = 0F,
    val x2: Float? = null,
    val y2: Float? = null,
)

private fun ImageCrop.intrinsicSizeWithin(
    imageWidth: Int,
    imageHeight: Int,
): Pair<Int, Int> {
    val safeWidth = imageWidth.coerceAtLeast(1).toFloat()
    val safeHeight = imageHeight.coerceAtLeast(1).toFloat()
    val left = x1.takeIf(Float::isFinite)?.coerceIn(0F, (safeWidth - 1F).coerceAtLeast(0F)) ?: 0F
    val top = y1.takeIf(Float::isFinite)?.coerceIn(0F, (safeHeight - 1F).coerceAtLeast(0F)) ?: 0F
    val right = x2?.takeIf(Float::isFinite)?.coerceIn(left + 1F, safeWidth) ?: safeWidth
    val bottom = y2?.takeIf(Float::isFinite)?.coerceIn(top + 1F, safeHeight) ?: safeHeight
    return (right - left).roundToInt().coerceAtLeast(1) to
        (bottom - top).roundToInt().coerceAtLeast(1)
}

private data class CropRequest(
    val url: String,
    val crop: ImageCrop,
)

private fun String.parseCropRequest(): CropRequest? {
    val separator = lastIndexOf('@')
    if (separator <= 0 || separator == lastIndex) return null
    var x1 = 0F
    var y1 = 0F
    var x2: Float? = null
    var y2: Float? = null
    var foundCoordinate = false
    substring(separator + 1).split('&').forEach { parameter ->
        val axis = parameter.substringBefore('=').lowercase()
        val values = parameter.substringAfter('=', "").split('-', limit = 2)
        if (values.size != 2) return@forEach
        val start = values[0].toFloatOrNull() ?: return@forEach
        val end = values[1].toFloatOrNull() ?: return@forEach
        if (end <= start) return@forEach
        when (axis) {
            "x" -> {
                x1 = start
                x2 = end
                foundCoordinate = true
            }

            "y" -> {
                y1 = start
                y2 = end
                foundCoordinate = true
            }
        }
    }
    return if (foundCoordinate) CropRequest(substring(0, separator), ImageCrop(x1, y1, x2, y2)) else null
}

data class ComicShelfEntry(
    val comic: Comic,
    val onClick: () -> Unit,
    val caption: String? = null,
    val progress: Float? = null,
)

/** A titled row of covers that runs to the screen edge, so a cut-off cover hints that it scrolls. */
@Composable
fun ComicShelf(
    title: String,
    entries: List<ComicShelfEntry>,
    scale: Double,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(
            title = title,
            modifier = Modifier.padding(horizontal = 16.dp),
            onClick = onSeeAll,
        )
        val rowState = rememberLazyListState()
        LazyRow(
            state = rowState,
            modifier = Modifier.fillMaxWidth().horizontalWheelScroll(rowState),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries.size, key = { index ->
                "${entries[index].comic.sourceKey}:${entries[index].comic.id}"
            }) { index ->
                val entry = entries[index]
                ComicCard(
                    comic = entry.comic,
                    onClick = entry.onClick,
                    modifier = Modifier.width(comicCardCompactWidth(scale)),
                    scale = scale,
                    caption = entry.caption,
                    readingProgress = entry.progress,
                )
            }
        }
    }
}

/** Groups settings-like rows. Content sections use [SectionHeader]. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    SmallTitle(
        text = text,
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
    )
}

/** Heading of a content section; when it leads somewhere the whole row is the link. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1F),
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
        if (onClick != null) {
            Icon(
                imageVector = MiuixIcons.Symbol.ChevronForward.vector,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
