package com.lings.venera

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.createChildTransition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.data.DataSyncPhase
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.application_locked
import com.lings.venera.generated.resources.authenticate_to_continue
import com.lings.venera.generated.resources.authentication_failed
import com.lings.venera.generated.resources.categories
import com.lings.venera.generated.resources.explore
import com.lings.venera.generated.resources.failed_to_initialize_application
import com.lings.venera.generated.resources.favorites
import com.lings.venera.generated.resources.home
import com.lings.venera.generated.resources.incorrect_pin
import com.lings.venera.generated.resources.open_comic
import com.lings.venera.generated.resources.pin
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.search
import com.lings.venera.generated.resources.settings
import com.lings.venera.generated.resources.shut_down
import com.lings.venera.generated.resources.unlock
import com.lings.venera.generated.resources.uploading_data
import com.lings.venera.generated.resources.wait_for_the_upload_to_finish_or_shut_down_now
import com.lings.venera.i18n.LocalContentLocalization
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.i18n.localizedString
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.AuthenticationResult
import com.lings.venera.platform.PlatformServices
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalAppContainer
import com.lings.venera.ui.LocalComicCoverPreviewFraction
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.LocalSharedElementActive
import com.lings.venera.ui.LocalSharedElementVisibilityScope
import com.lings.venera.ui.LocalSharedTransitionScope
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.LocalWindowBackdropEnabled
import com.lings.venera.ui.LocalWindowFrameActive
import com.lings.venera.ui.LocalWindowFrameRounded
import com.lings.venera.ui.SelectableIcon
import com.lings.venera.ui.TrainingTour
import com.lings.venera.ui.VENERA_LINK_PATTERN
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.WindowDragArea
import com.lings.venera.ui.WindowFrameContentPadding
import com.lings.venera.ui.WindowFrameCornerRadius
import com.lings.venera.ui.captureVeneraBackdrop
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppFeedbackBottomPadding
import com.lings.venera.ui.components.AppUiHost
import com.lings.venera.ui.components.LoadingState
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.SourceUiHost
import com.lings.venera.ui.components.VeneraBrandMark
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.pages.AboutPage
import com.lings.venera.ui.pages.AppLockPage
import com.lings.venera.ui.pages.AppearanceSettingsPage
import com.lings.venera.ui.pages.BackupPage
import com.lings.venera.ui.pages.CategoriesPage
import com.lings.venera.ui.pages.CategoryComicsPage
import com.lings.venera.ui.pages.CollectionEditPage
import com.lings.venera.ui.pages.CollectionsPage
import com.lings.venera.ui.pages.ComicArchivePage
import com.lings.venera.ui.pages.ComicCoverViewer
import com.lings.venera.ui.pages.ComicDetailsPage
import com.lings.venera.ui.pages.CommentsPage
import com.lings.venera.ui.pages.ContentSettingsPage
import com.lings.venera.ui.pages.DebugPage
import com.lings.venera.ui.pages.DownloadsPage
import com.lings.venera.ui.pages.ExplorePage
import com.lings.venera.ui.pages.ExploreRootPage
import com.lings.venera.ui.pages.FavoriteFolderPage
import com.lings.venera.ui.pages.FavoriteFoldersPage
import com.lings.venera.ui.pages.FollowUpdatesPage
import com.lings.venera.ui.pages.GeneralSettingsPage
import com.lings.venera.ui.pages.HistoryPage
import com.lings.venera.ui.pages.HomePage
import com.lings.venera.ui.pages.ImageFavoritesPage
import com.lings.venera.ui.pages.LibraryPage
import com.lings.venera.ui.pages.LocalComicsPage
import com.lings.venera.ui.pages.LocalDetailsPage
import com.lings.venera.ui.pages.LocalReaderPage
import com.lings.venera.ui.pages.LogsPage
import com.lings.venera.ui.pages.NetworkFavoriteEditPage
import com.lings.venera.ui.pages.NetworkFavoritesPage
import com.lings.venera.ui.pages.NetworkSettingsPage
import com.lings.venera.ui.pages.OpenSourceLicensesPage
import com.lings.venera.ui.pages.RankingPage
import com.lings.venera.ui.pages.ReadLaterPage
import com.lings.venera.ui.pages.ReaderKeyBindingsPage
import com.lings.venera.ui.pages.ReaderPage
import com.lings.venera.ui.pages.ReaderSettingsPage
import com.lings.venera.ui.pages.ReadingStatisticsPage
import com.lings.venera.ui.pages.SearchPage
import com.lings.venera.ui.pages.SettingsPage
import com.lings.venera.ui.pages.SourceCodeEditorPage
import com.lings.venera.ui.pages.SourceLoginPage
import com.lings.venera.ui.pages.SourceSettingsPage
import com.lings.venera.ui.pages.SourcesPage
import com.lings.venera.ui.pages.SpecialReaderSettingsPage
import com.lings.venera.ui.parseContentRoute
import com.lings.venera.ui.rememberVeneraBackdrop
import com.lings.venera.ui.rememberVeneraIndication
import com.lings.venera.ui.resolveLocalComicDetails
import com.lings.venera.ui.vector
import com.lings.venera.ui.veneraTextStyles
import com.lings.venera.ui.walkThrough
import com.lings.venera.ui.windowChromeMaterialColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.NavigationRailValue
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

private val rootDestinations =
    listOf(
        RootDestination(Res.string.home, VeneraIcons.Home),
        RootDestination(Res.string.favorites, VeneraIcons.Favorites),
        RootDestination(Res.string.explore, VeneraIcons.Explore),
        RootDestination(Res.string.categories, VeneraIcons.Categories),
    )

internal enum class StartupUiStage { Waiting, Interactive, FullyReady }

internal fun startupUiStage(
    state: AppStartupState,
    initialRoot: Int,
    sourcesReady: Boolean,
    platform: AppPlatform,
): StartupUiStage =
    when {
        state is AppStartupState.Failed -> StartupUiStage.Interactive

        state !is AppStartupState.Ready -> StartupUiStage.Waiting

        initialRoot < 2 || sourcesReady -> StartupUiStage.FullyReady

        // Explore and Categories already show navigation and skeletons while sources initialize.
        platform == AppPlatform.Android -> StartupUiStage.Interactive

        else -> StartupUiStage.Waiting
    }

@Composable
fun VeneraApp(
    platformServices: PlatformServices,
    providedContainer: AppContainer? = null,
    closeContainerOnDispose: Boolean = true,
    shutdownRequested: Boolean = false,
    onShutdownReady: () -> Unit = {},
    onForceShutdown: () -> Unit = {},
    onStartupUiReady: (Boolean) -> Unit = {},
    trainingTour: TrainingTour? = null,
    contentFrame: @Composable (@Composable () -> Unit) -> Unit = { content -> content() },
) {
    val container =
        remember(platformServices, providedContainer) { providedContainer ?: AppContainer(platformServices) }
    val startupState by container.startupState.collectAsState()
    val sourcesReady by container.sourcesReady.collectAsState()
    val restoreInProgress by container.restoreInProgress.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(container) { container.startInitialization() }
    val currentOnStartupUiReady by rememberUpdatedState(onStartupUiReady)
    val startupStage =
        startupUiStage(
            startupState,
            initialRootIndex(container.settingsStore.settings.value.initialPage),
            sourcesReady,
            platformServices.platform,
        )
    LaunchedEffect(container, startupStage) {
        if (startupStage != StartupUiStage.Waiting) {
            withFrameNanos {}
            currentOnStartupUiReady(startupStage == StartupUiStage.FullyReady)
        }
    }
    DisposableEffect(container, closeContainerOnDispose) {
        onDispose { if (closeContainerOnDispose) container.close() }
    }
    val settings by container.settingsStore.settings.collectAsState()
    val localizationState by container.contentLocalization.state.collectAsState()
    val dynamicColorEnabled = settings.dynamicColorEnabled && platformServices.supportsDynamicColors
    val dynamicColorSeed = if (dynamicColorEnabled) platformServices.dynamicColorSeed else null
    val colorSchemeMode =
        resolveThemeColorSchemeMode(
            themeMode = settings.themeMode,
            manualColor = settings.color,
            dynamicColorEnabled = dynamicColorEnabled,
        )
    val themeController =
        remember(
            colorSchemeMode,
            settings.color,
            dynamicColorEnabled,
            dynamicColorSeed,
            settings.themeColorSpec,
            settings.themePaletteStyle,
        ) {
            ThemeController(
                colorSchemeMode = colorSchemeMode,
                keyColor =
                    resolveThemeKeyColor(
                        manualColor = settings.color,
                        dynamicColorEnabled = dynamicColorEnabled,
                        dynamicColorSeed = dynamicColorSeed,
                    ),
                colorSpec = settings.themeColorSpec.toThemeColorSpec(),
                paletteStyle = settings.themePaletteStyle.toThemePaletteStyle(),
            )
        }
    val textStyles = remember { veneraTextStyles() }

    CompositionLocalProvider(
        LocalContentLocalization provides container.contentLocalization,
        LocalResourceLocale provides localizationState.locale,
        LocalAppContainer provides container,
    ) {
        MiuixTheme(controller = themeController, textStyles = textStyles) {
            CompositionLocalProvider(
                LocalIndication provides rememberVeneraIndication(),
                LocalVisualEffectsEnabled provides
                    (settings.blurEffectsEnabled && platformServices.supportsBlurEffects),
            ) {
                contentFrame {
                    AppUiHost {
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (val state = startupState) {
                                AppStartupState.Idle, AppStartupState.Loading -> {
                                    LoadingState()
                                }

                                is AppStartupState.Failed -> {
                                    MessageState(
                                        title = stringResource(Res.string.failed_to_initialize_application),
                                        message = localizedString(state.message),
                                        action = {
                                            TextButton(
                                                stringResource(Res.string.retry),
                                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                                onClick = { scope.launch { container.retryInitialization() } },
                                            )
                                        },
                                    )
                                }

                                is AppStartupState.Ready -> {
                                    LockedContent(container, trainingTour)
                                }
                            }
                            if (shutdownRequested) {
                                if (startupState is AppStartupState.Ready) {
                                    UploadShutdownGuard(
                                        container = container,
                                        onShutdownReady = onShutdownReady,
                                        onForceShutdown = onForceShutdown,
                                    )
                                } else if (!restoreInProgress) {
                                    LaunchedEffect(startupState, onShutdownReady) { onShutdownReady() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Root pages draw under the floating bar; [LocalRootNavigationBottomPadding] clears their last item. */
@Composable
private fun MobileRootScaffold(
    selectedRoot: Int,
    onSelectedRoot: (Int) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (LayerBackdrop?) -> Unit,
) {
    val backdrop = rememberVeneraBackdrop()
    val navigationPageVisible = LocalNavigationPageVisible.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            RootBottomNavigationBar(
                selectedRoot = selectedRoot,
                onSelectedRoot = onSelectedRoot,
                onSearch = onSearch,
                backdrop = backdrop,
            )
        },
    ) { padding ->
        val navigationOverlayPadding = padding.calculateBottomPadding() + 8.dp
        AppFeedbackBottomPadding(if (navigationPageVisible) navigationOverlayPadding else 0.dp)
        CompositionLocalProvider(
            LocalRootNavigationBottomPadding provides navigationOverlayPadding,
        ) {
            content(backdrop)
        }
    }
}

/** Selection must not change item identity: MIUIX uses the complete item as its Compose key. */
internal fun rootGlassNavigationItems(labels: List<String>): List<GlassNavigationItem> {
    require(labels.size == rootDestinations.size)
    return rootDestinations.mapIndexed { index, destination ->
        GlassNavigationItem(
            icon = destination.icon.outlined,
            label = labels[index],
            contentDescription = labels[index],
        )
    }
}

/** Search is global, so it sits beside the tabs instead of being repeated inside every root page. */
@Composable
private fun RootBottomNavigationBar(
    selectedRoot: Int,
    onSelectedRoot: (Int) -> Unit,
    onSearch: () -> Unit,
    backdrop: LayerBackdrop?,
) {
    val navigationBarBottom =
        WindowInsets.navigationBars
            .asPaddingValues()
            .calculateBottomPadding()
    val labels = rootDestinations.map { stringResource(it.label) }
    val items = remember(labels) { rootGlassNavigationItems(labels) }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = maxOf(20.dp, navigationBarBottom + 8.dp)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassNavigationBar(
            items = items,
            selectedIndex = selectedRoot,
            onSelect = onSelectedRoot,
            backdrop = backdrop,
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            defaultWindowInsetsPadding = false,
            selectedColor = MiuixTheme.colorScheme.primary,
            trailingAction = {
                GlassIconButton(
                    onClick = onSearch,
                    backdrop = backdrop,
                    size = GlassNavigationBarDefaults.Height,
                    shadow = GlassShadows.Float,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Search.vector,
                        contentDescription = stringResource(Res.string.search),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            },
        )
    }
}

@Composable
private fun UploadShutdownGuard(
    container: AppContainer,
    onShutdownReady: () -> Unit,
    onForceShutdown: () -> Unit,
) {
    val syncStatus by container.dataSyncService.status.collectAsState()
    LaunchedEffect(syncStatus.phase, onShutdownReady) {
        if (syncStatus.phase != DataSyncPhase.Uploading) onShutdownReady()
    }
    if (syncStatus.phase == DataSyncPhase.Uploading) {
        AppDialog(
            show = true,
            title = stringResource(Res.string.uploading_data),
            summary = stringResource(Res.string.wait_for_the_upload_to_finish_or_shut_down_now),
            onDismissRequest = {},
            confirmText = stringResource(Res.string.shut_down),
            destructive = true,
            onConfirm = onForceShutdown,
        )
    }
}

@Composable
private fun LockedContent(
    container: AppContainer,
    trainingTour: TrainingTour?,
) {
    val settings by container.settingsStore.settings.collectAsState()
    var unlocked by remember(settings.authorizationRequired) { mutableStateOf(!settings.authorizationRequired) }
    var obscured by remember { mutableStateOf(false) }
    var backgrounded by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var authenticationAttempt by remember { mutableIntStateOf(0) }
    var authenticating by remember { mutableStateOf(false) }
    val authenticationReason = stringResource(Res.string.authenticate_to_continue)
    val authenticationFailed = stringResource(Res.string.authentication_failed)
    val incorrectPin = stringResource(Res.string.incorrect_pin)
    LaunchedEffect(container, settings.authorizationRequired) {
        container.platformServices.appObscuredEvents.collect {
            if (settings.authorizationRequired) obscured = true
        }
    }
    LaunchedEffect(container, settings.authorizationRequired) {
        container.platformServices.appBackgroundedEvents.collect {
            if (settings.authorizationRequired) {
                backgrounded = true
                unlocked = false
                pin = ""
                error = null
            }
        }
    }
    LaunchedEffect(container) {
        container.platformServices.appResumedEvents.collect {
            backgrounded = false
            obscured = false
        }
    }
    LaunchedEffect(
        settings.authorizationRequired,
        unlocked,
        backgrounded,
        authenticationReason,
        authenticationAttempt,
    ) {
        if (!settings.authorizationRequired) {
            unlocked = true
            return@LaunchedEffect
        }
        if (unlocked || backgrounded) return@LaunchedEffect
        authenticating = true
        try {
            when (container.platformServices.authenticate(authenticationReason)) {
                AuthenticationResult.Success -> {
                    error = null
                    unlocked = true
                }

                AuthenticationResult.Failed -> {
                    error = authenticationFailed
                }

                AuthenticationResult.Unavailable -> {
                    if (!container.authStore.hasPin) {
                        AppLogger.warning(
                            "Auth",
                            "App lock was enabled without an available authenticator; continuing safely",
                        )
                        unlocked = true
                    }
                }
            }
        } finally {
            authenticating = false
        }
    }
    val contentLocked = !unlocked || obscured
    val focusManager = LocalFocusManager.current
    LaunchedEffect(contentLocked) {
        if (contentLocked) focusManager.clearFocus(force = true)
    }

    fun unlockWithPin() {
        if (pin.length < 4) return
        if (container.authStore.verifyPin(pin)) {
            error = null
            unlocked = true
        } else {
            error = incorrectPin
            pin = ""
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier.fillMaxSize().then(
                    if (contentLocked) {
                        Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            AppNavigation(container, allowClipboardPrompts = unlocked && !obscured, trainingTour = trainingTour)
        }
        if (unlocked && !obscured) SourceUiHost(container)
        if (!unlocked || obscured) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.background),
            ) {
                if (!obscured) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .safeDrawingPadding()
                                .imePadding()
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            MiuixIcons.Symbol.Lock.vector,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MiuixTheme.colorScheme.primary,
                        )
                        Text(
                            stringResource(Res.string.application_locked),
                            modifier = Modifier.padding(top = 16.dp),
                            style = MiuixTheme.textStyles.title3,
                        )
                        if (container.authStore.hasPin) {
                            TextField(
                                value = pin,
                                onValueChange = { value -> pin = value.filter(Char::isDigit).take(12) },
                                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(top = 20.dp),
                                label = stringResource(Res.string.pin),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions =
                                    KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Done,
                                    ),
                                keyboardActions = KeyboardActions(onDone = { unlockWithPin() }),
                            )
                            TextButton(
                                text = stringResource(Res.string.unlock),
                                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(top = 12.dp),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                enabled = pin.length >= 4,
                                onClick = ::unlockWithPin,
                            )
                        }
                        TextButton(
                            text = stringResource(Res.string.retry),
                            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(top = 8.dp),
                            enabled = !authenticating,
                            onClick = {
                                error = null
                                authenticationAttempt++
                            },
                        )
                        if (error != null) {
                            Text(
                                error.orEmpty(),
                                modifier = Modifier.padding(top = 8.dp),
                                color = MiuixTheme.colorScheme.error,
                                style = MiuixTheme.textStyles.body2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(
    container: AppContainer,
    allowClipboardPrompts: Boolean,
    trainingTour: TrainingTour?,
) {
    val settings by container.settingsStore.settings.collectAsState()
    var selectedRoot by rememberSaveable { mutableIntStateOf(initialRootIndex(settings.initialPage)) }
    val routes = remember { mutableStateListOf<NavigationEntry>() }
    val current = routes.lastOrNull()
    var nextRouteId by remember { mutableLongStateOf(0L) }
    val stateHolder = rememberSaveableStateHolder()
    val navigationScope = rememberCoroutineScope()
    var manualAnimation by remember { mutableStateOf<NavigationAnimation?>(null) }
    var manualAnimationProgress by remember { mutableFloatStateOf(1F) }
    var manualExitProgress by remember { mutableFloatStateOf(0F) }
    var navigationAnimationJob by remember { mutableStateOf<Job?>(null) }
    var cachedPredictiveProgress by remember { mutableFloatStateOf(0F) }
    var cachedPredictiveEdge by remember { mutableIntStateOf(NavigationEvent.EDGE_LEFT) }
    var cachedPredictiveTouchY by remember { mutableFloatStateOf(0F) }
    val sharedElementTransitionState = remember { SeekableTransitionState(ROOT_NAVIGATION_ID) }
    val sharedElementTransition =
        rememberTransition(sharedElementTransitionState, label = "Shared element navigation")
    val navigationEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    val predictiveEvent by
        remember(navigationEventState) {
            derivedStateOf {
                val transition = navigationEventState.transitionState
                if (
                    transition is NavigationEventTransitionState.InProgress &&
                    transition.direction == NavigationEventTransitionState.TRANSITIONING_BACK
                ) {
                    transition.latestEvent
                } else {
                    null
                }
            }
        }

    fun settleNavigationAnimation() {
        navigationAnimationJob?.cancel()
        val active = manualAnimation
        if (
            active?.kind == NavigationAnimationKind.Pop ||
            active?.kind == NavigationAnimationKind.PredictiveCommit
        ) {
            if (routes.lastOrNull()?.id == active.fromId) routes.removeAt(routes.lastIndex)
        }
        manualAnimation = null
        manualAnimationProgress = 1F
        manualExitProgress = 0F
    }

    fun animatePush(route: AppRoute) {
        settleNavigationAnimation()
        val fromId = routes.lastOrNull()?.id ?: ROOT_NAVIGATION_ID
        val entry = NavigationEntry(id = ++nextRouteId, route = route)
        val animation =
            NavigationAnimation(
                kind = NavigationAnimationKind.Push,
                fromId = fromId,
                toId = entry.id,
            )
        manualAnimation = animation
        manualAnimationProgress = 0F
        routes += entry
        navigationAnimationJob =
            navigationScope.launch {
                // Give the destination one frame to attach expensive draw effects before timing the transition.
                withFrameNanos {}
                animate(
                    initialValue = 0F,
                    targetValue = 1F,
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                ) { value, _ ->
                    manualAnimationProgress = value
                }
                if (manualAnimation == animation) {
                    manualAnimationProgress = 1F
                    manualAnimation = null
                }
            }
    }

    val navigate: (AppRoute) -> Unit = { requestedRoute ->
        val route = requestedRoute.resolveLocalComicDetails(container.database.localComics::get)
        when (val previous = routes.lastOrNull()?.route) {
            is AppRoute.Reader if route is AppRoute.Reader &&
                previous.details.key == route.details.key -> {
                settleNavigationAnimation()
                routes[routes.lastIndex] = routes.last().copy(route = route)
            }

            is AppRoute.LocalReader if route is AppRoute.LocalReader &&
                previous.comic.comicId == route.comic.comicId &&
                previous.comic.sourceKey == route.comic.sourceKey -> {
                settleNavigationAnimation()
                routes[routes.lastIndex] = routes.last().copy(route = route)
            }

            is AppRoute.FavoriteFolder if route is AppRoute.FavoriteFolder -> {
                settleNavigationAnimation()
                routes[routes.lastIndex] = routes.last().copy(route = route)
            }

            else -> {
                animatePush(route)
            }
        }
    }
    val back: () -> Unit = back@{
        settleNavigationAnimation()
        val fromId = routes.lastOrNull()?.id ?: return@back
        val toId = routes.getOrNull(routes.lastIndex - 1)?.id ?: ROOT_NAVIGATION_ID
        val animation =
            NavigationAnimation(
                kind = NavigationAnimationKind.Pop,
                fromId = fromId,
                toId = toId,
            )
        manualAnimation = animation
        manualAnimationProgress = 0F
        navigationAnimationJob =
            navigationScope.launch {
                animate(
                    initialValue = 0F,
                    targetValue = 1F,
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                ) { value, _ ->
                    manualAnimationProgress = value
                }
                if (manualAnimation == animation && routes.lastOrNull()?.id == fromId) {
                    routes.removeAt(routes.lastIndex)
                    manualAnimationProgress = 1F
                    manualAnimation = null
                }
            }
    }
    val openComic: (com.lings.venera.model.Comic) -> Unit = { comic -> navigate(AppRoute.Details(comic)) }
    if (trainingTour != null) {
        LaunchedEffect(trainingTour) {
            trainingTour.walkThrough(
                container = container,
                rootCount = rootDestinations.size,
                selectRoot = { index ->
                    settleNavigationAnimation()
                    routes.clear()
                    selectedRoot = index
                },
                navigate = navigate,
                back = back,
            )
        }
    }
    var clipboardRoute by remember { mutableStateOf<AppRoute.Details?>(null) }
    var clipboardTitle by remember { mutableStateOf("") }

    LaunchedEffect(predictiveEvent) {
        predictiveEvent?.let { event ->
            cachedPredictiveProgress = event.progress.coerceIn(0F, 1F)
            cachedPredictiveEdge = event.swipeEdge
            cachedPredictiveTouchY = event.touchY
        }
    }

    suspend fun checkClipboardLink() {
        if (container.platformServices.platform != AppPlatform.Android) return
        runCatching {
            val text = container.platformServices.readClipboardText().orEmpty()
            val match = VENERA_LINK_PATTERN.find(text) ?: return@runCatching
            val link = match.value
            val lastHandled =
                (container.implicitDataStore.data.value["lastHandledClipboard"] as? JsonPrimitive)
                    ?.contentOrNull
            if (link == lastHandled) return@runCatching
            container.implicitDataStore.put("lastHandledClipboard", JsonPrimitive(link))
            val route = parseContentRoute(link) as? AppRoute.Details ?: return@runCatching
            if (container.sourceService.sources.value
                    .none { source -> source.key == route.comic.sourceKey }
            ) {
                return@runCatching
            }
            val visible = routes.lastOrNull()?.route as? AppRoute.Details
            if (visible?.comic?.key == route.comic.key) return@runCatching
            clipboardTitle =
                text
                    .substring(0, match.range.first)
                    .trim()
                    .takeIf(String::isNotBlank)
                    ?: route.comic.title
            clipboardRoute = route
        }.onFailure { throwable ->
            AppLogger.warning("Clipboard", "Failed to handle a comic link from the clipboard", throwable)
        }
    }

    LaunchedEffect(container) {
        checkClipboardLink()
        container.platformServices.appResumedEvents.collect { checkClipboardLink() }
    }

    if (allowClipboardPrompts) {
        clipboardRoute?.let { route ->
            AppConfirmDialog(
                show = true,
                title = stringResource(Res.string.open_comic),
                message = clipboardTitle,
                onDismissRequest = { clipboardRoute = null },
                onConfirm = {
                    clipboardRoute = null
                    navigate(route)
                },
            )
        }
    }

    LaunchedEffect(container) {
        container.platformServices.incomingLinks.collect { value ->
            val direct = parseContentRoute(value)
            if (direct != null) {
                if (
                    direct is AppRoute.Details &&
                    container.sourceService.sources.value
                        .none { source -> source.key == direct.comic.sourceKey }
                ) {
                    navigate(
                        AppRoute.Search(
                            initialQuery = direct.comic.title.ifBlank { direct.comic.id },
                        ),
                    )
                } else {
                    navigate(direct)
                }
                return@collect
            }
            val normalized = value.trim()
            if (normalized.startsWith("http://", true) || normalized.startsWith("https://", true)) {
                when (val result = container.sourceService.resolveLink(normalized)) {
                    is AppResult.Success -> {
                        val key = result.value
                        if (key != null) {
                            navigate(
                                AppRoute.Details(
                                    com.lings.venera.model.Comic(
                                        id = key.id,
                                        sourceKey = key.sourceKey,
                                        title = key.id,
                                        cover = "",
                                    ),
                                ),
                            )
                        } else {
                            navigate(AppRoute.Search(initialQuery = normalized))
                        }
                    }

                    is AppResult.Failure -> {
                        navigate(AppRoute.Search(initialQuery = normalized))
                    }
                }
            } else if (normalized.isNotEmpty()) {
                navigate(AppRoute.Search(initialQuery = normalized))
            }
        }
    }

    NavigationBackHandler(
        state = navigationEventState,
        isBackEnabled = routes.isNotEmpty() && allowClipboardPrompts && manualAnimation == null,
        onBackCancelled = {
            val fromId = routes.lastOrNull()?.id
            if (fromId != null && cachedPredictiveProgress > 0F) {
                val animation =
                    NavigationAnimation(
                        kind = NavigationAnimationKind.PredictiveCancel,
                        fromId = fromId,
                        toId = routes.getOrNull(routes.lastIndex - 1)?.id ?: ROOT_NAVIGATION_ID,
                        edge = cachedPredictiveEdge,
                        touchY = cachedPredictiveTouchY,
                    )
                val initialProgress = cachedPredictiveProgress
                manualAnimation = animation
                manualAnimationProgress = initialProgress
                manualExitProgress = 0F
                navigationAnimationJob =
                    navigationScope.launch {
                        animate(
                            initialValue = initialProgress,
                            targetValue = 0F,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                        ) { value, _ ->
                            manualAnimationProgress = value
                        }
                        if (manualAnimation == animation) {
                            manualAnimation = null
                            manualAnimationProgress = 1F
                        }
                        cachedPredictiveProgress = 0F
                    }
            } else {
                cachedPredictiveProgress = 0F
            }
        },
        onBackCompleted = {
            val fromId = routes.lastOrNull()?.id ?: return@NavigationBackHandler
            if (cachedPredictiveProgress <= 0F) {
                back()
                return@NavigationBackHandler
            }
            val animation =
                NavigationAnimation(
                    kind = NavigationAnimationKind.PredictiveCommit,
                    fromId = fromId,
                    toId = routes.getOrNull(routes.lastIndex - 1)?.id ?: ROOT_NAVIGATION_ID,
                    edge = cachedPredictiveEdge,
                    touchY = cachedPredictiveTouchY,
                )
            val initialProgress = cachedPredictiveProgress
            manualAnimation = animation
            manualAnimationProgress = initialProgress
            manualExitProgress = 0F
            navigationAnimationJob =
                navigationScope.launch {
                    animate(
                        initialValue = 0F,
                        targetValue = 1F,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                    ) { value, _ ->
                        manualExitProgress = value
                        manualAnimationProgress = initialProgress + (1F - initialProgress) * value
                    }
                    if (manualAnimation == animation && routes.lastOrNull()?.id == fromId) {
                        routes.removeAt(routes.lastIndex)
                        manualAnimation = null
                        manualAnimationProgress = 1F
                        manualExitProgress = 0F
                    }
                    cachedPredictiveProgress = 0F
                }
        },
    )

    val gestureFrame =
        predictiveEvent?.let { event ->
            NavigationAnimationFrame(
                kind = NavigationAnimationKind.PredictiveDrag,
                fromId = current?.id ?: ROOT_NAVIGATION_ID,
                toId = routes.getOrNull(routes.lastIndex - 1)?.id ?: ROOT_NAVIGATION_ID,
                progress = event.progress.coerceIn(0F, 1F),
                edge = event.swipeEdge,
                touchY = event.touchY,
            )
        }
    val animationFrame =
        manualAnimation?.let { animation ->
            NavigationAnimationFrame(
                kind = animation.kind,
                fromId = animation.fromId,
                toId = animation.toId,
                progress = manualAnimationProgress,
                exitProgress = manualExitProgress,
                edge = animation.edge,
                touchY = animation.touchY,
            )
        } ?: gestureFrame
    val coverPreviewPageId =
        animationFrame?.let { frame ->
            val fromEntry = routes.firstOrNull { entry -> entry.id == frame.fromId }
            val toEntry = routes.firstOrNull { entry -> entry.id == frame.toId }
            when (fromEntry?.route) {
                is AppRoute.Details if toEntry?.route is AppRoute.ComicCover &&
                    fromEntry.route.comic.key == toEntry.route.details.key -> toEntry.id

                is AppRoute.ComicCover if toEntry?.route is AppRoute.Details &&
                    fromEntry.route.details.key == toEntry.route.comic.key -> fromEntry.id

                else -> null
            }
        }
    val sharedElementsEnabled =
        animationFrame == null ||
            animationFrame.kind == NavigationAnimationKind.Push ||
            coverPreviewPageId != null
    val coverPreviewFraction =
        if (animationFrame == null || coverPreviewPageId == null) {
            null
        } else if (animationFrame.toId == coverPreviewPageId) {
            animationFrame.progress.coerceIn(0F, 1F)
        } else {
            1F - animationFrame.progress.coerceIn(0F, 1F)
        }
    val currentId = current?.id ?: ROOT_NAVIGATION_ID
    val latestAnimationFrame by rememberUpdatedState(animationFrame)
    LaunchedEffect(
        sharedElementTransitionState,
        animationFrame?.fromId,
        animationFrame?.toId,
        currentId,
    ) {
        if (animationFrame == null) {
            sharedElementTransitionState.snapTo(currentId)
        } else {
            sharedElementTransitionState.snapTo(animationFrame.fromId)
            snapshotFlow {
                latestAnimationFrame
                    ?.takeIf { frame ->
                        frame.fromId == animationFrame.fromId && frame.toId == animationFrame.toId
                    }?.progress
            }.filterNotNull()
                .collectLatest { progress ->
                    sharedElementTransitionState.seekTo(
                        fraction = progress.coerceIn(0F, 1F),
                        targetState = animationFrame.toId,
                    )
                }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val externalDesktopShell = LocalWindowFrameActive.current
        val usesDesktopNavigationRail =
            externalDesktopShell && maxWidth >= DesktopNavigationRailMinWidth
        // Restore the rail with the incoming page, not after the outgoing reader is removed.
        val layoutRoute =
            if (animationFrame != null) {
                routes.firstOrNull { it.id == animationFrame.toId }?.route
            } else {
                current?.route
            }
        val isImmersiveRoute = layoutRoute is AppRoute.Reader || layoutRoute is AppRoute.LocalReader
        val navigationStack: @Composable () -> Unit = {
            SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                val sharedTransitionScope = this
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides sharedTransitionScope,
                    LocalComicCoverPreviewFraction provides coverPreviewFraction,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        RetainedNavigationPage(
                            id = ROOT_NAVIGATION_ID,
                            stackIndex = 0,
                            isCurrent = current == null,
                            allowMouseBack = false,
                            animation = animationFrame,
                            coverPreviewPageId = coverPreviewPageId,
                            onBack = back,
                        ) {
                            val sharedElementVisibilityScope =
                                rememberNavigationSharedElementVisibilityScope(
                                    transition = sharedElementTransition,
                                    pageId = ROOT_NAVIGATION_ID,
                                )
                            CompositionLocalProvider(
                                LocalNavigationPageVisible provides (current == null),
                                LocalSharedElementActive provides
                                    (
                                        sharedElementsEnabled &&
                                            (
                                                current == null ||
                                                    (
                                                        animationFrame != null &&
                                                            (
                                                                animationFrame.fromId == ROOT_NAVIGATION_ID ||
                                                                    animationFrame.toId == ROOT_NAVIGATION_ID
                                                            )
                                                    )
                                            )
                                    ),
                                LocalSharedElementVisibilityScope provides sharedElementVisibilityScope,
                            ) {
                                stateHolder.SaveableStateProvider(ROOT_NAVIGATION_ID.toString()) {
                                    RootNavigation(
                                        container = container,
                                        selectedRoot = selectedRoot,
                                        onSelectedRoot = { selectedRoot = it },
                                        navigate = navigate,
                                        openComic = openComic,
                                        externalDesktopShell = usesDesktopNavigationRail,
                                    )
                                }
                            }
                        }
                        routes.forEachIndexed { index, entry ->
                            key(entry.id) {
                                RetainedNavigationPage(
                                    id = entry.id,
                                    stackIndex = index + 1,
                                    isCurrent = entry.id == currentId,
                                    allowMouseBack = allowClipboardPrompts,
                                    animation = animationFrame,
                                    coverPreviewPageId = coverPreviewPageId,
                                    onBack = back,
                                ) {
                                    val sharedElementVisibilityScope =
                                        rememberNavigationSharedElementVisibilityScope(
                                            transition = sharedElementTransition,
                                            pageId = entry.id,
                                        )
                                    CompositionLocalProvider(
                                        LocalNavigationPageVisible provides (entry.id == currentId),
                                        LocalSharedElementActive provides
                                            (
                                                sharedElementsEnabled &&
                                                    (
                                                        entry.id == currentId ||
                                                            (
                                                                animationFrame != null &&
                                                                    (
                                                                        animationFrame.fromId == entry.id ||
                                                                            animationFrame.toId == entry.id
                                                                    )
                                                            )
                                                    )
                                            ),
                                        LocalSharedElementVisibilityScope provides sharedElementVisibilityScope,
                                    ) {
                                        stateHolder.SaveableStateProvider(entry.id.toString()) {
                                            NavigationRoutePage(
                                                container = container,
                                                route = entry.route,
                                                back = back,
                                                navigate = navigate,
                                                openComic = openComic,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (externalDesktopShell) {
            DesktopNavigationShell(
                selectedRoot = selectedRoot,
                onSelectedRoot = { index ->
                    settleNavigationAnimation()
                    routes.clear()
                    selectedRoot = index
                },
                navigate = navigate,
                initiallyExpanded = maxWidth >= 1_100.dp,
                showNavigationRail = usesDesktopNavigationRail && !isImmersiveRoute,
                content = navigationStack,
            )
        } else {
            navigationStack()
        }
    }
}

@Composable
private fun RetainedNavigationPage(
    id: Long,
    stackIndex: Int,
    isCurrent: Boolean,
    allowMouseBack: Boolean,
    animation: NavigationAnimationFrame?,
    coverPreviewPageId: Long?,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val isFrom = animation?.fromId == id
    val isTo = animation?.toId == id
    val isPredictive = animation?.kind?.isPredictive == true
    val isCoverPreviewTransition = coverPreviewPageId != null
    val isCoverPreviewPage = coverPreviewPageId == id
    val clipsToCard = isFrom && isPredictive && !isCoverPreviewTransition
    val pageShape = RoundedCornerShape(28.dp)
    val predictiveProgress =
        if (clipsToCard) {
            animation.progress.coerceIn(0F, 1F)
        } else {
            0F
        }
    val isDarkTheme = isSystemInDarkTheme()
    val shadowModifier =
        if (predictiveProgress > 0F) {
            Modifier.dropShadow(
                shape = pageShape,
                shadow =
                    Shadow(
                        radius = (14F + predictiveProgress * 12F).dp,
                        spread = (predictiveProgress * 2F).dp,
                        color = Color.Black,
                        alpha = if (isDarkTheme) 0.42F else 0.2F,
                    ),
            )
        } else {
            Modifier
        }
    val predictiveScrimAlpha =
        if (clipsToCard) {
            PREDICTIVE_BACK_SCRIM_ALPHA * (1F - animation.exitProgress.coerceIn(0F, 1F))
        } else {
            0F
        }
    val interactionModifier =
        if (isCurrent && allowMouseBack) {
            Modifier.pointerInput(id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isBackPressed) {
                            event.changes.forEach { change -> change.consume() }
                            onBack()
                        }
                    }
                }
            }
        } else {
            Modifier
        }
    val accessibilityModifier =
        if (isCurrent) {
            Modifier
        } else {
            Modifier.semantics { hideFromAccessibility() }
        }
    if (predictiveScrimAlpha > 0F) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .zIndex(stackIndex - 0.5F)
                    .background(Color.Black.copy(alpha = predictiveScrimAlpha)),
        )
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .zIndex(stackIndex.toFloat())
                .graphicsLayer {
                    alpha = if (isCurrent || isFrom || isTo) 1F else 0F
                    val frame = animation ?: return@graphicsLayer
                    val progress = frame.progress.coerceIn(0F, 1F)
                    if (isCoverPreviewTransition) {
                        if (isCoverPreviewPage) {
                            alpha = if (isTo) progress else 1F - progress
                        }
                        return@graphicsLayer
                    }
                    when (frame.kind) {
                        NavigationAnimationKind.Push -> {
                            when {
                                isFrom -> {
                                    val scale = 1F - 0.05F * progress
                                    scaleX = scale
                                    scaleY = scale
                                }

                                isTo -> {
                                    val scale = 0.9F + 0.1F * progress
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = size.width * 0.06F * (1F - progress)
                                    alpha = progress
                                }
                            }
                        }

                        NavigationAnimationKind.Pop -> {
                            when {
                                isFrom -> {
                                    val scale = 1F - 0.1F * progress
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = size.width * 0.08F * progress
                                    alpha = 1F - progress
                                }

                                isTo -> {
                                    val scale = 0.95F + 0.05F * progress
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = 0.72F + 0.28F * progress
                                }
                            }
                        }

                        NavigationAnimationKind.PredictiveDrag,
                        NavigationAnimationKind.PredictiveCancel,
                        NavigationAnimationKind.PredictiveCommit,
                        -> {
                            when {
                                isFrom -> {
                                    val scale = 1F - 0.15F * progress
                                    val pivotX = if (frame.edge == NavigationEvent.EDGE_LEFT) 0.8F else 0.2F
                                    val pivotY =
                                        if (size.height > 0F && frame.touchY > 0F) {
                                            (frame.touchY / size.height).coerceIn(0.1F, 0.9F)
                                        } else {
                                            0.5F
                                        }
                                    val direction = if (frame.edge == NavigationEvent.EDGE_RIGHT) -1F else 1F
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(pivotX, pivotY)
                                    translationX = size.width * frame.exitProgress * direction
                                    alpha = 1F - frame.exitProgress * 0.12F
                                }
                            }
                        }
                    }
                }.then(shadowModifier)
                .then(accessibilityModifier)
                .then(interactionModifier),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (clipsToCard) {
                            Modifier.clip(pageShape)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            content()
        }
    }
}

@Composable
private fun NavigationRoutePage(
    container: AppContainer,
    route: AppRoute,
    back: () -> Unit,
    navigate: (AppRoute) -> Unit,
    openComic: (com.lings.venera.model.Comic) -> Unit,
) {
    when (route) {
        AppRoute.About -> {
            AboutPage(container, back) { navigate(AppRoute.OpenSourceLicenses) }
        }

        AppRoute.OpenSourceLicenses -> {
            OpenSourceLicensesPage(container, back)
        }

        AppRoute.Settings -> {
            SettingsPage(container, navigate, onBack = back)
        }

        AppRoute.Sources -> {
            SourcesPage(container, back, navigate)
        }

        AppRoute.SourceRepositories -> {
            SourcesPage(container, back, navigate, initialTab = 2)
        }

        AppRoute.History -> {
            HistoryPage(container, back, openComic) { navigate(AppRoute.ReadingStatistics) }
        }

        AppRoute.ReadingStatistics -> {
            ReadingStatisticsPage(container, back, openComic)
        }

        AppRoute.ReadLater -> {
            ReadLaterPage(container, back, openComic)
        }

        AppRoute.FollowUpdates -> {
            FollowUpdatesPage(container, back, openComic)
        }

        AppRoute.Collections -> {
            CollectionsPage(container, back, navigate)
        }

        is AppRoute.CollectionEdit -> {
            CollectionEditPage(container, route.collectionId, back, navigate)
        }

        AppRoute.LocalComics -> {
            LocalComicsPage(
                container = container,
                onBack = back,
                openLocal = { comic -> navigate(AppRoute.LocalDetails(comic)) },
                openSourceDetails = { comic ->
                    navigate(
                        AppRoute.Details(
                            com.lings.venera.model.Comic(
                                id = comic.comicId,
                                sourceKey = comic.sourceKey,
                                title = comic.title,
                                cover = container.localLibrary.cover(comic).toString(),
                                subtitle = comic.subtitle,
                                tags = comic.tags,
                            ),
                        ),
                    )
                },
            )
        }

        is AppRoute.LocalDetails -> {
            LocalDetailsPage(container, route.comic, back, navigate = navigate) { comic, chapter ->
                navigate(AppRoute.LocalReader(comic, chapter, showEntryLoadingHero = true))
            }
        }

        AppRoute.ImageFavorites -> {
            ImageFavoritesPage(container, back, navigate)
        }

        AppRoute.Downloads -> {
            DownloadsPage(container, back)
        }

        AppRoute.Logs -> {
            LogsPage(container, back)
        }

        AppRoute.Debug -> {
            DebugPage(container, back, navigate)
        }

        AppRoute.Backup -> {
            BackupPage(container, back, navigate)
        }

        AppRoute.ComicArchive -> {
            ComicArchivePage(container, back)
        }

        AppRoute.AppLock -> {
            AppLockPage(container, back)
        }

        AppRoute.ReaderSettings -> {
            ReaderSettingsPage(container, back, onOpenKeyBindings = { navigate(AppRoute.ReaderKeyBindings) })
        }

        AppRoute.ReaderKeyBindings -> {
            ReaderKeyBindingsPage(container, back)
        }

        AppRoute.SpecialReaderSettings -> {
            SpecialReaderSettingsPage(container, back, navigate)
        }

        is AppRoute.SourceReaderSettings -> {
            ReaderSettingsPage(container, back, sourceKey = route.sourceKey)
        }

        AppRoute.GeneralSettings -> {
            GeneralSettingsPage(container, back) { navigate(AppRoute.ReadingStatistics) }
        }

        is AppRoute.ComicReaderSettings -> {
            ReaderSettingsPage(container, back, route.comicId, route.sourceKey, route.comicTitle)
        }

        AppRoute.NetworkSettings -> {
            NetworkSettingsPage(container, back) { navigate(AppRoute.SourceRepositories) }
        }

        AppRoute.AppearanceSettings -> {
            AppearanceSettingsPage(container, back)
        }

        AppRoute.ContentSettings -> {
            ContentSettingsPage(container, back, navigate)
        }

        is AppRoute.ContentSettingsDetail -> {
            ContentSettingsPage(container, back, navigate, route.destination)
        }

        is AppRoute.Search -> {
            SearchPage(container, route, back, openComic)
        }

        is AppRoute.Details -> {
            ComicDetailsPage(container, route.comic, back, navigate)
        }

        is AppRoute.ComicCover -> {
            ComicCoverViewer(container, route.details, back)
        }

        is AppRoute.Reader -> {
            ReaderPage(container, route, back, navigate)
        }

        is AppRoute.LocalReader -> {
            LocalReaderPage(container, route, back, navigate)
        }

        is AppRoute.Explore -> {
            ExplorePage(container, route, back, openComic, navigate)
        }

        is AppRoute.Categories -> {
            CategoriesPage(container, route.sourceKey, back, navigate)
        }

        is AppRoute.CategoryComics -> {
            CategoryComicsPage(container, route, back, openComic)
        }

        is AppRoute.FavoriteFolder -> {
            FavoriteFolderPage(
                container = container,
                folderName = route.name,
                onBack = back,
                navigate = navigate,
                onFolderRenamed = { name -> navigate(AppRoute.FavoriteFolder(name)) },
            )
        }

        AppRoute.FavoriteFolders -> {
            FavoriteFoldersPage(container, back) { folder -> navigate(AppRoute.FavoriteFolder(folder)) }
        }

        is AppRoute.NetworkFavorites -> {
            NetworkFavoritesPage(container, route, back, openComic)
        }

        is AppRoute.NetworkFavoriteEdit -> {
            NetworkFavoriteEditPage(container, route.details, back)
        }

        is AppRoute.Comments -> {
            CommentsPage(container, route.details, route.chapterId, back, navigate)
        }

        is AppRoute.SourceSettings -> {
            SourceSettingsPage(container, route.sourceKey, back, navigate)
        }

        is AppRoute.SourceCodeEditor -> {
            SourceCodeEditorPage(container, route.sourceKey, back)
        }

        is AppRoute.SourceLogin -> {
            SourceLoginPage(container, route.sourceKey, back)
        }

        is AppRoute.Ranking -> {
            RankingPage(container, route.sourceKey, back, openComic)
        }
    }
}

@Composable
internal fun DesktopNavigationShell(
    selectedRoot: Int,
    onSelectedRoot: (Int) -> Unit,
    navigate: (AppRoute) -> Unit,
    initiallyExpanded: Boolean,
    showNavigationRail: Boolean,
    content: @Composable () -> Unit,
) {
    val contentShape =
        if (LocalWindowFrameRounded.current) {
            RoundedCornerShape(WindowFrameCornerRadius)
        } else {
            RectangleShape
        }
    DesktopNavigationLayout(
        showNavigationRail = showNavigationRail,
        navigationRail = {
            DesktopNavigationRail(
                selectedRoot = selectedRoot,
                onSelectedRoot = onSelectedRoot,
                navigate = navigate,
                initiallyExpanded = initiallyExpanded,
            )
        },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(contentShape)
                    .background(MiuixTheme.colorScheme.surface),
        ) {
            content()
        }
    }
}

/** Changing reader immersion only changes placement; the rail and navigation stack keep their state. */
@Composable
internal fun DesktopNavigationLayout(
    showNavigationRail: Boolean,
    navigationRail: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Box { navigationRail() }
            Box { content() }
        },
    ) { measurables, constraints ->
        val rail = measurables[0].measure(constraints.copy(minWidth = 0))
        val leading = if (showNavigationRail) rail.width else WindowFrameContentPadding.roundToPx()
        val contentWidth = (constraints.maxWidth - leading).coerceAtLeast(0)
        val page = measurables[1].measure(constraints.copy(minWidth = contentWidth, maxWidth = contentWidth))
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (showNavigationRail) rail.placeRelative(0, 0)
            page.placeRelative(leading, 0)
        }
    }
}

@Composable
private fun RootNavigation(
    container: AppContainer,
    selectedRoot: Int,
    onSelectedRoot: (Int) -> Unit,
    navigate: (AppRoute) -> Unit,
    openComic: (com.lings.venera.model.Comic) -> Unit,
    externalDesktopShell: Boolean,
) {
    val rootPagerState =
        rememberPagerState(
            initialPage = selectedRoot,
            pageCount = rootDestinations::size,
        )
    val rootPagerScope = rememberCoroutineScope()
    val latestOnSelectedRoot by rememberUpdatedState(onSelectedRoot)
    var requestedRoot by remember { mutableStateOf<Int?>(null) }
    val navigationSelectedRoot by
        remember(rootPagerState) {
            derivedStateOf { requestedRoot ?: rootPagerState.currentPage }
        }
    val selectRoot: (Int) -> Unit = { index ->
        val target = index.coerceIn(rootDestinations.indices)
        if (target != selectedRoot) onSelectedRoot(target)
        if (
            requestedRoot != target &&
            (
                target != rootPagerState.currentPage ||
                    rootPagerState.currentPageOffsetFraction != 0F
            )
        ) {
            requestedRoot = target
            rootPagerScope.launch {
                try {
                    rootPagerState.animateScrollToPage(target)
                } finally {
                    if (requestedRoot == target) requestedRoot = null
                }
            }
        }
    }
    LaunchedEffect(rootPagerState) {
        snapshotFlow { rootPagerState.settledPage }
            .collect { settledRoot -> latestOnSelectedRoot(settledRoot) }
    }
    LaunchedEffect(selectedRoot) {
        val target = selectedRoot.coerceIn(rootDestinations.indices)
        if (
            requestedRoot != target &&
            (
                target != rootPagerState.currentPage ||
                    rootPagerState.currentPageOffsetFraction != 0F
            )
        ) {
            requestedRoot = target
            try {
                rootPagerState.animateScrollToPage(target)
            } finally {
                if (requestedRoot == target) requestedRoot = null
            }
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val rootActions =
            listOf(
                appMenuItem(
                    text = stringResource(Res.string.settings),
                    icon = MiuixIcons.Symbol.Settings.vector,
                    onClick = { navigate(AppRoute.Settings) },
                ),
            )
        if (externalDesktopShell) {
            AnimatedRootPage(
                container = container,
                pagerState = rootPagerState,
                navigate = navigate,
                openComic = openComic,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (maxWidth >= DesktopNavigationRailMinWidth) {
            val windowFrameActive = LocalWindowFrameActive.current
            val initiallyExpanded = maxWidth >= 1_100.dp
            val windowContentShape =
                if (LocalWindowFrameRounded.current) {
                    RoundedCornerShape(WindowFrameCornerRadius)
                } else {
                    RectangleShape
                }
            Row(modifier = Modifier.fillMaxSize()) {
                DesktopNavigationRail(
                    selectedRoot = navigationSelectedRoot,
                    onSelectedRoot = selectRoot,
                    navigate = navigate,
                    initiallyExpanded = initiallyExpanded,
                )
                AnimatedRootPage(
                    container = container,
                    pagerState = rootPagerState,
                    navigate = navigate,
                    openComic = openComic,
                    modifier =
                        Modifier
                            .weight(1F)
                            .then(
                                if (windowFrameActive) {
                                    Modifier
                                        .clip(windowContentShape)
                                        .background(MiuixTheme.colorScheme.surface)
                                } else {
                                    Modifier
                                },
                            ),
                )
            }
        } else {
            MobileRootScaffold(
                selectedRoot = navigationSelectedRoot,
                onSelectedRoot = selectRoot,
                onSearch = { navigate(AppRoute.Search()) },
            ) { backdrop ->
                AnimatedRootPage(
                    container = container,
                    pagerState = rootPagerState,
                    navigate = navigate,
                    openComic = openComic,
                    modifier = Modifier.captureVeneraBackdrop(backdrop),
                    actions = rootActions,
                )
            }
        }
    }
}

@Composable
private fun DesktopNavigationRail(
    selectedRoot: Int,
    onSelectedRoot: (Int) -> Unit,
    navigate: (AppRoute) -> Unit,
    initiallyExpanded: Boolean,
) {
    val railColor =
        if (LocalWindowFrameActive.current) {
            Color.Transparent
        } else {
            windowChromeMaterialColor(LocalWindowBackdropEnabled.current)
        }
    val railState =
        rememberNavigationRailState(
            initialValue =
                if (initiallyExpanded) {
                    NavigationRailValue.Expanded
                } else {
                    NavigationRailValue.Collapsed
                },
        )
    WindowDragArea {
        Box(modifier = Modifier.fillMaxHeight()) {
            NavigationRail(
                state = railState,
                color = railColor,
                showDivider = false,
            ) {
                rootDestinations.forEachIndexed { index, destination ->
                    val selected = index == selectedRoot
                    NavigationRailItem(
                        selected = selected,
                        onClick = { onSelectedRoot(index) },
                        icon = destination.icon.forState(selected),
                        label = stringResource(destination.label),
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                NavigationRailItem(
                    selected = false,
                    onClick = { navigate(AppRoute.Search()) },
                    icon = MiuixIcons.Symbol.Search.vector,
                    label = stringResource(Res.string.search),
                )
                NavigationRailItem(
                    selected = false,
                    onClick = { navigate(AppRoute.Settings) },
                    icon = MiuixIcons.Symbol.Settings.vector,
                    label = stringResource(Res.string.settings),
                )
                Spacer(modifier = Modifier.height(64.dp))
            }

            VeneraBrandMark(
                color = MiuixTheme.colorScheme.primary.copy(alpha = 0.72F),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 24.dp, bottom = 24.dp)
                        .size(32.dp),
            )
        }
    }
}

internal fun initialRootIndex(storedValue: String): Int = storedValue.toIntOrNull()?.coerceIn(0, 3) ?: 0

@Composable
private fun AnimatedRootPage(
    container: AppContainer,
    pagerState: PagerState,
    navigate: (AppRoute) -> Unit,
    openComic: (com.lings.venera.model.Comic) -> Unit,
    modifier: Modifier = Modifier,
    actions: List<DropdownItem> = emptyList(),
) {
    val parentVisible = LocalNavigationPageVisible.current
    val parentSharedElementActive = LocalSharedElementActive.current
    val parentSharedElementVisibilityScope = LocalSharedElementVisibilityScope.current
    val visitedRoots = remember { mutableStateListOf(pagerState.currentPage) }
    val revealedRoot by
        remember(pagerState) {
            derivedStateOf {
                val direction = pagerState.currentPageOffsetFraction.compareTo(0F)
                if (direction == 0) {
                    null
                } else {
                    (pagerState.currentPage + direction).takeIf(rootDestinations.indices::contains)
                }
            }
        }
    val currentRoot = pagerState.currentPage
    val targetRoot = pagerState.targetPage
    LaunchedEffect(currentRoot, targetRoot, revealedRoot) {
        listOfNotNull(currentRoot, targetRoot, revealedRoot).forEach { root ->
            if (root !in visitedRoots) visitedRoots += root
        }
    }
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = rootDestinations.lastIndex,
        key = { root -> root },
    ) { root ->
        val shouldRender =
            root in visitedRoots ||
                root == currentRoot ||
                root == targetRoot ||
                root == revealedRoot
        if (shouldRender) {
            val isCurrent = root == pagerState.currentPage
            val isSettled =
                root == pagerState.settledPage && !pagerState.isScrollInProgress
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isCurrent) {
                                Modifier
                            } else {
                                Modifier.semantics { hideFromAccessibility() }
                            },
                        ),
            ) {
                CompositionLocalProvider(
                    LocalNavigationPageVisible provides (parentVisible && isCurrent),
                    LocalSharedElementActive provides (parentSharedElementActive && isSettled),
                    LocalSharedElementVisibilityScope provides
                        if (isSettled) {
                            parentSharedElementVisibilityScope
                        } else {
                            null
                        },
                ) {
                    RootPage(container, root, navigate, openComic, Modifier.fillMaxSize(), actions)
                }
            }
        }
    }
}

@Composable
private fun RootPage(
    container: AppContainer,
    selectedRoot: Int,
    navigate: (AppRoute) -> Unit,
    openComic: (com.lings.venera.model.Comic) -> Unit,
    modifier: Modifier,
    actions: List<DropdownItem> = emptyList(),
) {
    when (selectedRoot) {
        0 -> {
            HomePage(container, navigate, openComic, modifier, actions)
        }

        1 -> {
            LibraryPage(container, navigate, modifier)
        }

        2 -> {
            ExploreRootPage(container, navigate, openComic, modifier)
        }

        else -> {
            ExploreRootPage(
                container = container,
                navigate = navigate,
                openComic = openComic,
                modifier = modifier,
                categoriesOnly = true,
            )
        }
    }
}

private data class RootDestination(
    val label: StringResource,
    val icon: SelectableIcon,
)

private data class NavigationEntry(
    val id: Long,
    val route: AppRoute,
)

private data class NavigationAnimation(
    val kind: NavigationAnimationKind,
    val fromId: Long,
    val toId: Long,
    val edge: Int = NavigationEvent.EDGE_LEFT,
    val touchY: Float = 0F,
)

private data class NavigationAnimationFrame(
    val kind: NavigationAnimationKind,
    val fromId: Long,
    val toId: Long,
    val progress: Float,
    val exitProgress: Float = 0F,
    val edge: Int = NavigationEvent.EDGE_LEFT,
    val touchY: Float = 0F,
)

private class NavigationSharedElementVisibilityScope(
    override val transition: Transition<EnterExitState>,
) : AnimatedVisibilityScope

@OptIn(ExperimentalTransitionApi::class)
@Composable
private fun rememberNavigationSharedElementVisibilityScope(
    transition: Transition<Long>,
    pageId: Long,
): AnimatedVisibilityScope {
    val visibilityTransition =
        transition.createChildTransition(label = "Shared element page $pageId") { visiblePageId ->
            if (visiblePageId == pageId) EnterExitState.Visible else EnterExitState.PostExit
        }
    return remember(visibilityTransition) {
        NavigationSharedElementVisibilityScope(visibilityTransition)
    }
}

private enum class NavigationAnimationKind(
    val isPredictive: Boolean = false,
) {
    Push,
    Pop,
    PredictiveDrag(isPredictive = true),
    PredictiveCancel(isPredictive = true),
    PredictiveCommit(isPredictive = true),
}

private const val ROOT_NAVIGATION_ID = 0L
private const val PREDICTIVE_BACK_SCRIM_ALPHA = 0.5F
private val DesktopNavigationRailMinWidth = 720.dp

private fun String.toThemeColor(): Color? =
    when (lowercase()) {
        "red" -> Color(0xFFE5484D)
        "pink" -> Color(0xFFE93D82)
        "purple" -> Color(0xFF8E4EC6)
        "green" -> Color(0xFF30A46C)
        "orange" -> Color(0xFFF76B15)
        "system", "blue" -> Color(0xFF3482FF)
        else -> null
    }

internal fun usesMonetColors(
    manualColor: String,
    dynamicColorEnabled: Boolean,
): Boolean = dynamicColorEnabled || manualColor.toThemeColor() != null

internal fun resolveThemeColorSchemeMode(
    themeMode: String,
    manualColor: String,
    dynamicColorEnabled: Boolean,
): ColorSchemeMode {
    val monet = usesMonetColors(manualColor, dynamicColorEnabled)
    return when (themeMode.lowercase()) {
        "light" -> if (monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        "dark" -> if (monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
        else -> if (monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
    }
}

internal fun resolveThemeKeyColor(
    manualColor: String,
    dynamicColorEnabled: Boolean,
    dynamicColorSeed: Int?,
): Color? =
    if (dynamicColorEnabled) {
        dynamicColorSeed?.let(::Color)
    } else {
        manualColor.toThemeColor()
    }

private fun String.toThemeColorSpec(): ThemeColorSpec =
    if (equals("2021", ignoreCase = true)) ThemeColorSpec.Spec2021 else ThemeColorSpec.Spec2025

private fun String.toThemePaletteStyle(): ThemePaletteStyle =
    when (lowercase()) {
        "neutral" -> ThemePaletteStyle.Neutral
        "vibrant" -> ThemePaletteStyle.Vibrant
        "expressive" -> ThemePaletteStyle.Expressive
        "rainbow" -> ThemePaletteStyle.Rainbow
        "fruitsalad" -> ThemePaletteStyle.FruitSalad
        "monochrome" -> ThemePaletteStyle.Monochrome
        "fidelity" -> ThemePaletteStyle.Fidelity
        "content" -> ThemePaletteStyle.Content
        else -> ThemePaletteStyle.TonalSpot
    }
