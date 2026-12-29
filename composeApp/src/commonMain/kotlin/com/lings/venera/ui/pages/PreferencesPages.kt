package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.data.clearImageCache
import com.lings.venera.data.moveLocalLibrary
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.animate_page_transitions
import com.lings.venera.generated.resources.appearance
import com.lings.venera.generated.resources.append_chapter_comments_after_the_final_page
import com.lings.venera.generated.resources.application_settings
import com.lings.venera.generated.resources.auto_clear_history
import com.lings.venera.generated.resources.auto_page_turning_interval
import com.lings.venera.generated.resources.auto_scroll_speed
import com.lings.venera.generated.resources.auto_scroll_speed_summary
import com.lings.venera.generated.resources.available_while_the_reader_is_open
import com.lings.venera.generated.resources.blur_effects
import com.lings.venera.generated.resources.blur_navigation_and_elevated_surfaces_when_supported
import com.lings.venera.generated.resources.bottom_navigation_style
import com.lings.venera.generated.resources.brief
import com.lings.venera.generated.resources.cache_cleared
import com.lings.venera.generated.resources.cache_limit
import com.lings.venera.generated.resources.cache_used
import com.lings.venera.generated.resources.check_application_releases
import com.lings.venera.generated.resources.check_comic_source_updates
import com.lings.venera.generated.resources.check_for_updates
import com.lings.venera.generated.resources.check_for_updates_on_startup
import com.lings.venera.generated.resources.check_now_2ce5dd
import com.lings.venera.generated.resources.choose_how_the_main_destinations_are_displayed
import com.lings.venera.generated.resources.choose_how_theme_colors_are_generated
import com.lings.venera.generated.resources.choose_the_color_generation_specification
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.clear_all_cached_images
import com.lings.venera.generated.resources.clear_cache
import com.lings.venera.generated.resources.clear_specific_reader_settings_for_this_comic
import com.lings.venera.generated.resources.clear_specific_reader_settings_for_this_device
import com.lings.venera.generated.resources.clear_specific_reader_settings_for_this_source
import com.lings.venera.generated.resources.color_specification
import com.lings.venera.generated.resources.comic
import com.lings.venera.generated.resources.comic_display
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.comment_font_size
import com.lings.venera.generated.resources.compact
import com.lings.venera.generated.resources.content
import com.lings.venera.generated.resources.continuous
import com.lings.venera.generated.resources.current_chapter_only
import com.lings.venera.generated.resources.custom_image_processing
import com.lings.venera.generated.resources.detailed
import com.lings.venera.generated.resources.detect_long_strip_comics
import com.lings.venera.generated.resources.detect_long_strip_comics_summary
import com.lings.venera.generated.resources.device
import com.lings.venera.generated.resources.disabled
import com.lings.venera.generated.resources.display
import com.lings.venera.generated.resources.display_mode_of_comic_list
import com.lings.venera.generated.resources.display_mode_of_comic_tile
import com.lings.venera.generated.resources.display_time_battery_info_in_reader
import com.lings.venera.generated.resources.dns_overrides
import com.lings.venera.generated.resources.dns_overrides_one_host_address_per_line
import com.lings.venera.generated.resources.double_tap_to_zoom
import com.lings.venera.generated.resources.download_threads
import com.lings.venera.generated.resources.downloads_and_cache
import com.lings.venera.generated.resources.dynamic_color
import com.lings.venera.generated.resources.enable
import com.lings.venera.generated.resources.enable_comic_specific_settings
import com.lings.venera.generated.resources.enable_device_specific_settings
import com.lings.venera.generated.resources.enable_source_specific_settings
import com.lings.venera.generated.resources.expressive
import com.lings.venera.generated.resources.fidelity
import com.lings.venera.generated.resources.floating
import com.lings.venera.generated.resources.fruit_salad
import com.lings.venera.generated.resources.gallery_only
import com.lings.venera.generated.resources.higher_values_use_more_memory
import com.lings.venera.generated.resources.history_retention_delete_confirmation
import com.lings.venera.generated.resources.ignore_invalid_certificates
import com.lings.venera.generated.resources.initial_page
import com.lings.venera.generated.resources.interaction
import com.lings.venera.generated.resources.invalid_dns_override_line
import com.lings.venera.generated.resources.javascript
import com.lings.venera.generated.resources.keep_for_days_days
import com.lings.venera.generated.resources.keep_reader_settings_independent_on_this_device
import com.lings.venera.generated.resources.keep_the_platform_status_bar_visible
import com.lings.venera.generated.resources.keyboard_shortcuts
import com.lings.venera.generated.resources.language
import com.lings.venera.generated.resources.layout
import com.lings.venera.generated.resources.limit_image_width
import com.lings.venera.generated.resources.local_library_updated_moved_moved_missing_missing
import com.lings.venera.generated.resources.long_press_to_zoom
import com.lings.venera.generated.resources.long_press_zoom_position
import com.lings.venera.generated.resources.maintenance
import com.lings.venera.generated.resources.monochrome
import com.lings.venera.generated.resources.mouse_scroll_speed
import com.lings.venera.generated.resources.moving_local_comics
import com.lings.venera.generated.resources.navigation
import com.lings.venera.generated.resources.network
import com.lings.venera.generated.resources.network_and_storage
import com.lings.venera.generated.resources.network_settings
import com.lings.venera.generated.resources.network_settings_saved
import com.lings.venera.generated.resources.neutral
import com.lings.venera.generated.resources.new_version_available_version
import com.lings.venera.generated.resources.next_chapter_only
import com.lings.venera.generated.resources.number_of_images_preloaded
import com.lings.venera.generated.resources.only_applies_when_multiple_images_are_shown
import com.lings.venera.generated.resources.open_release_page
import com.lings.venera.generated.resources.page_animation
import com.lings.venera.generated.resources.paging
import com.lings.venera.generated.resources.palette_style
import com.lings.venera.generated.resources.press_position
import com.lings.venera.generated.resources.previous_and_next_chapters
import com.lings.venera.generated.resources.previous_chapter_only
import com.lings.venera.generated.resources.proxy
import com.lings.venera.generated.resources.proxy_system_direct_host_port
import com.lings.venera.generated.resources.quick_collect_image
import com.lings.venera.generated.resources.rainbow
import com.lings.venera.generated.resources.reader_background
import com.lings.venera.generated.resources.reader_image_save_directory
import com.lings.venera.generated.resources.reader_image_save_directory_hint
import com.lings.venera.generated.resources.reader_image_save_directory_unset
import com.lings.venera.generated.resources.reader_information_background
import com.lings.venera.generated.resources.reader_preload_scope
import com.lings.venera.generated.resources.reader_settings
import com.lings.venera.generated.resources.reading_mode
import com.lings.venera.generated.resources.reading_statistics
import com.lings.venera.generated.resources.reading_stats_record
import com.lings.venera.generated.resources.reading_stats_view
import com.lings.venera.generated.resources.reverse_chapters_in_details_and_reader
import com.lings.venera.generated.resources.reverse_default_chapter_order
import com.lings.venera.generated.resources.reverse_tap_to_turn_pages
import com.lings.venera.generated.resources.run_the_javascript_image_processor_after_downloading
import com.lings.venera.generated.resources.save
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.screen_center
import com.lings.venera.generated.resources.screens_per_minute
import com.lings.venera.generated.resources.send_the_requested_host_name_during_tls_negotiation
import com.lings.venera.generated.resources.server_name_indication
import com.lings.venera.generated.resources.settings_saved
import com.lings.venera.generated.resources.show_a_background_behind_page_numbers_and_status_information
import com.lings.venera.generated.resources.show_a_bookmark_badge_for_local_favorites
import com.lings.venera.generated.resources.show_chapter_comments
import com.lings.venera.generated.resources.show_comments_at_chapter_end
import com.lings.venera.generated.resources.show_comments_from_the_reader
import com.lings.venera.generated.resources.show_favorite_status_on_comic_tile
import com.lings.venera.generated.resources.show_page_number
import com.lings.venera.generated.resources.show_reader_status_information
import com.lings.venera.generated.resources.show_single_image_on_first_page
import com.lings.venera.generated.resources.show_system_status_bar
import com.lings.venera.generated.resources.show_the_current_and_total_page
import com.lings.venera.generated.resources.size_of_comic_tile
import com.lings.venera.generated.resources.some_cache_files_could_not_be_cleared_error
import com.lings.venera.generated.resources.source_repositories
import com.lings.venera.generated.resources.special_settings
import com.lings.venera.generated.resources.special_settings_priority
import com.lings.venera.generated.resources.special_settings_scope
import com.lings.venera.generated.resources.standard
import com.lings.venera.generated.resources.storage_path_for_local_comics
import com.lings.venera.generated.resources.swap_previous_and_next_tap_areas
import com.lings.venera.generated.resources.tap_screen_areas_to_turn_pages
import com.lings.venera.generated.resources.tap_to_turn_pages
import com.lings.venera.generated.resources.temporarily_zoom_the_current_image
import com.lings.venera.generated.resources.the_number_of_pic_in_screen_for_landscape_only_gallery_mode
import com.lings.venera.generated.resources.the_number_of_pic_in_screen_for_portrait_only_gallery_mode
import com.lings.venera.generated.resources.theme
import com.lings.venera.generated.resources.theme_color
import com.lings.venera.generated.resources.theme_mode
import com.lings.venera.generated.resources.tonal_spot
import com.lings.venera.generated.resources.turn_page_by_volume_keys
import com.lings.venera.generated.resources.use_independent_reader_settings_for_this_comic
import com.lings.venera.generated.resources.use_independent_reader_settings_for_this_source
import com.lings.venera.generated.resources.use_only_temporarily_on_a_trusted_network
import com.lings.venera.generated.resources.use_the_configured_proxy_for_sync_and_backup
import com.lings.venera.generated.resources.use_wallpaper_colors_on_supported_android_versions
import com.lings.venera.generated.resources.user
import com.lings.venera.generated.resources.vibrant
import com.lings.venera.generated.resources.webdav_proxy
import com.lings.venera.generated.resources.when_using_continuous_top_to_bottom_mode
import com.lings.venera.generated.resources.wide_pages_alone
import com.lings.venera.generated.resources.zoom_the_current_image
import com.lings.venera.i18n.getLocalizedString
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.ReaderMode
import com.lings.venera.model.ReaderPreloadScope
import com.lings.venera.platform.AppPlatform
import com.lings.venera.settings.READER_AUTO_SCROLL_SPEED_RANGE
import com.lings.venera.settings.ReaderTapZones
import com.lings.venera.settings.clearComicReaderSettings
import com.lings.venera.settings.clearDeviceReaderSettings
import com.lings.venera.settings.clearSourceReaderSettings
import com.lings.venera.settings.effectiveReaderSettings
import com.lings.venera.settings.isComicReaderSettingsEnabled
import com.lings.venera.settings.isDeviceReaderSettingsEnabled
import com.lings.venera.settings.isSourceReaderSettingsEnabled
import com.lings.venera.settings.withComicReaderSettingsEnabled
import com.lings.venera.settings.withDeviceReaderSettingsEnabled
import com.lings.venera.settings.withReaderSetting
import com.lings.venera.settings.withSourceReaderSettingsEnabled
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.SettingsInputCard
import com.lings.venera.ui.components.SettingsSlider
import com.lings.venera.ui.components.SettingsSwitch
import com.lings.venera.ui.components.clearResolvedImageModels
import com.lings.venera.ui.components.focusSetting
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.components.rememberSettingsListState
import com.lings.venera.ui.components.rememberSettingsSliderState
import com.lings.venera.ui.vector
import com.lings.venera.usesMonetColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt
import kotlin.time.Clock
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun ReaderSettingsPage(
    container: AppContainer,
    onBack: () -> Unit,
    comicId: String? = null,
    sourceKey: String? = null,
    comicTitle: String? = null,
    onOpenKeyBindings: (() -> Unit)? = null,
) {
    var editSource by remember(comicId, sourceKey) { mutableStateOf(comicId == null) }
    key(comicId, sourceKey, editSource) {
        ReaderSettingsContent(
            container = container,
            onBack = onBack,
            comicId = if (editSource) null else comicId,
            sourceKey = sourceKey,
            comicTitle = comicTitle,
            chooseScope = if (comicId != null && sourceKey != null) ({ editSource = it }) else null,
            onOpenKeyBindings = onOpenKeyBindings,
        )
    }
}

@Composable
private fun ReaderSettingsContent(
    container: AppContainer,
    onBack: () -> Unit,
    comicId: String?,
    sourceKey: String?,
    comicTitle: String?,
    chooseScope: ((Boolean) -> Unit)?,
    onOpenKeyBindings: (() -> Unit)?,
) {
    val globalSettings by container.settingsStore.settings.collectAsState()
    val settings =
        remember(globalSettings, comicId, sourceKey) {
            globalSettings.effectiveReaderSettings(comicId, sourceKey)
        }
    val scope = rememberSettingsCoroutineScope()
    val preloadImageCountSliderState = rememberSettingsSliderState(settings.preloadImageCount.toFloat(), scope)
    val autoPageTurningIntervalSliderState =
        rememberSettingsSliderState(settings.autoPageTurningInterval.toFloat(), scope)
    val readerScreenPicNumberForLandscapeSliderState =
        rememberSettingsSliderState(settings.readerScreenPicNumberForLandscape.toFloat(), scope)
    val readerScreenPicNumberForPortraitSliderState =
        rememberSettingsSliderState(settings.readerScreenPicNumberForPortrait.toFloat(), scope)
    val readerScrollSpeedSliderState = rememberSettingsSliderState(settings.readerScrollSpeed.toFloat(), scope)
    val commentFontSizeSliderState = rememberSettingsSliderState(settings.commentFontSize.toFloat(), scope)
    val nightFilterIntensitySliderState =
        rememberSettingsSliderState(settings.readerNightFilterIntensity.toFloat(), scope)
    val pageMarginSliderState = rememberSettingsSliderState(settings.readerPageMargin.toFloat(), scope)
    val autoScrollSpeedSliderState = rememberSettingsSliderState(settings.readerAutoScrollSpeed.toFloat(), scope)
    val screensPerMinute = stringResource(Res.string.screens_per_minute, VALUE_PLACEHOLDER)
    val autoScrollSpeedRange =
        READER_AUTO_SCROLL_SPEED_RANGE.first.toFloat()..READER_AUTO_SCROLL_SPEED_RANGE.last.toFloat()
    val listState = rememberSettingsListState()
    val customImageProcessing =
        remember(globalSettings.customImageProcessing) {
            TextFieldState(globalSettings.customImageProcessing)
        }
    var confirmClearReaderSettings by remember { mutableStateOf(false) }
    var choosingImageSaveDirectory by remember { mutableStateOf(false) }
    val comicSpecific = globalSettings.isComicReaderSettingsEnabled(comicId, sourceKey)
    val sourceSpecific = globalSettings.isSourceReaderSettingsEnabled(sourceKey)
    val deviceSpecific = globalSettings.isDeviceReaderSettingsEnabled()
    val clearSettingsMessage =
        stringResource(
            when {
                comicId != null -> Res.string.clear_specific_reader_settings_for_this_comic
                sourceKey != null -> Res.string.clear_specific_reader_settings_for_this_source
                else -> Res.string.clear_specific_reader_settings_for_this_device
            },
        )
    val canSaveCustomImageProcessing = !customImageProcessing.text.contentEquals(globalSettings.customImageProcessing)

    suspend fun saveReaderSetting(key: String, value: JsonElement) {
        container.settingsStore.update { current ->
            current.withReaderSetting(key, value, comicId, sourceKey)
        }
    }

    fun update(key: String, value: JsonElement) {
        scope.launch { saveReaderSetting(key, value) }
    }

    fun saveCustomImageProcessing() {
        if (!canSaveCustomImageProcessing) return
        scope.launch {
            container.settingsStore.update { current ->
                current.copy(customImageProcessing = customImageProcessing.text.toString())
            }
        }
    }

    AppConfirmDialog(
        show = confirmClearReaderSettings,
        title = stringResource(Res.string.clear),
        message = clearSettingsMessage,
        confirmText = stringResource(Res.string.clear),
        destructive = true,
        onDismissRequest = { confirmClearReaderSettings = false },
        onConfirm = {
            confirmClearReaderSettings = false
            scope.launch {
                container.settingsStore.update { current ->
                    when {
                        comicId != null && sourceKey != null -> current.clearComicReaderSettings(comicId, sourceKey)
                        sourceKey != null -> current.clearSourceReaderSettings(sourceKey)
                        else -> current.clearDeviceReaderSettings()
                    }
                }
            }
        },
    )

    PageScaffold(
        title = stringResource(Res.string.reader_settings),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (sourceKey != null) {
                item { SectionTitle(stringResource(Res.string.special_settings)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (chooseScope != null) {
                            AppDropdownPreference(
                                title = stringResource(Res.string.special_settings_scope),
                                summary = stringResource(Res.string.special_settings_priority),
                                items =
                                    listOf(
                                        stringResource(Res.string.comic),
                                        stringResource(Res.string.comic_source),
                                    ),
                                selectedIndex = if (comicId == null) 1 else 0,
                                onSelectedIndexChange = { chooseScope(it == 1) },
                            )
                        }
                        SettingsSwitch(
                            stringResource(
                                if (comicId != null) {
                                    Res.string.enable_comic_specific_settings
                                } else {
                                    Res.string.enable_source_specific_settings
                                },
                            ),
                            stringResource(
                                if (comicId != null) {
                                    Res.string.use_independent_reader_settings_for_this_comic
                                } else {
                                    Res.string.use_independent_reader_settings_for_this_source
                                },
                            ),
                            if (comicId != null) comicSpecific else sourceSpecific,
                        ) { enabled ->
                            scope.launch {
                                container.settingsStore.update {
                                    if (comicId != null) {
                                        it.withComicReaderSettingsEnabled(comicId, sourceKey, enabled, comicTitle)
                                    } else {
                                        it.withSourceReaderSettingsEnabled(sourceKey, enabled)
                                    }
                                }
                            }
                        }
                        val hasSavedSettings =
                            if (comicId != null) {
                                "$comicId@$sourceKey" in globalSettings.comicSpecificSettings
                            } else {
                                sourceKey in globalSettings.sourceSpecificSettings
                            }
                        if (hasSavedSettings) {
                            BasicComponent(
                                title = clearSettingsMessage,
                                endActions = {
                                    IconButton(onClick = { confirmClearReaderSettings = true }) {
                                        Icon(
                                            MiuixIcons.Symbol.Reset.vector,
                                            contentDescription = stringResource(Res.string.clear),
                                        )
                                    }
                                },
                                onClick = { confirmClearReaderSettings = true },
                            )
                        }
                    }
                }
            } else {
                item { SectionTitle(stringResource(Res.string.device)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SettingsSwitch(
                            stringResource(Res.string.enable_device_specific_settings),
                            stringResource(Res.string.keep_reader_settings_independent_on_this_device),
                            deviceSpecific,
                        ) { enabled ->
                            scope.launch {
                                container.settingsStore.update { it.withDeviceReaderSettingsEnabled(enabled) }
                            }
                        }
                        if (deviceSpecific) {
                            BasicComponent(
                                title = stringResource(Res.string.clear_specific_reader_settings_for_this_device),
                                endActions = {
                                    IconButton(onClick = { confirmClearReaderSettings = true }) {
                                        Icon(
                                            MiuixIcons.Symbol.Reset.vector,
                                            contentDescription = stringResource(Res.string.clear),
                                        )
                                    }
                                },
                                onClick = { confirmClearReaderSettings = true },
                            )
                        }
                    }
                }
            }
            item { SectionTitle(stringResource(Res.string.save_image)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        modifier = Modifier.focusSetting(stringResource(Res.string.reader_image_save_directory)),
                        title = stringResource(Res.string.reader_image_save_directory),
                        summary =
                            listOf(
                                globalSettings.readerImageSaveDirectory
                                    ?.let(container.platformServices::imageSaveDirectoryLabel)
                                    ?: stringResource(Res.string.reader_image_save_directory_unset),
                                stringResource(Res.string.reader_image_save_directory_hint),
                            ).joinToString("\n"),
                        enabled = !choosingImageSaveDirectory,
                        onClick = {
                            if (!choosingImageSaveDirectory) {
                                choosingImageSaveDirectory = true
                                scope.launch {
                                    try {
                                        container.readerImageSaver.selectDefaultDirectory()
                                    } finally {
                                        choosingImageSaveDirectory = false
                                    }
                                }
                            }
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.layout)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    val readerModes = ReaderMode.entries
                    AppDropdownPreference(
                        items = readerModes.map { mode -> localizedString(mode.translationKey()) },
                        selectedIndex =
                            readerModes.indexOf(ReaderMode.fromStorageValue(settings.readerMode)).coerceAtLeast(0),
                        title = stringResource(Res.string.reading_mode),
                        onSelectedIndexChange = { index ->
                            update("readerMode", JsonPrimitive(readerModes[index].storageValue))
                        },
                    )
                    if (comicId == null) {
                        SettingsSwitch(
                            stringResource(Res.string.detect_long_strip_comics),
                            stringResource(Res.string.detect_long_strip_comics_summary),
                            settings.detectLongStripComics,
                        ) { update("detectLongStripComics", JsonPrimitive(it)) }
                    }
                    SettingsSlider(
                        title = stringResource(Res.string.number_of_images_preloaded),
                        summary = stringResource(Res.string.higher_values_use_more_memory),
                        state = preloadImageCountSliderState,
                        valueText = { value -> value.roundToInt().toString() },
                        valueRange = 0f..16f,
                        steps = 15,
                        onValueCommitted = { value ->
                            saveReaderSetting("preloadImageCount", JsonPrimitive(value.roundToInt()))
                        },
                    )
                    val preloadScopes = ReaderPreloadScope.entries
                    AppDropdownPreference(
                        items =
                            listOf(
                                stringResource(Res.string.current_chapter_only),
                                stringResource(Res.string.previous_chapter_only),
                                stringResource(Res.string.next_chapter_only),
                                stringResource(Res.string.previous_and_next_chapters),
                            ),
                        selectedIndex =
                            preloadScopes.indexOf(
                                ReaderPreloadScope.fromStorageValue(settings.readerPreloadScope),
                            ),
                        title = stringResource(Res.string.reader_preload_scope),
                        onSelectedIndexChange = { index ->
                            update("readerPreloadScope", JsonPrimitive(preloadScopes[index].storageValue))
                        },
                    )
                    SettingsSlider(
                        title = stringResource(Res.string.auto_page_turning_interval),
                        state = autoPageTurningIntervalSliderState,
                        valueText = { value -> "${value.roundToInt()} s" },
                        valueRange = 1f..20f,
                        steps = 18,
                        onValueCommitted = { value ->
                            saveReaderSetting("autoPageTurningInterval", JsonPrimitive(value.roundToInt()))
                        },
                    )
                    SettingsSlider(
                        title = stringResource(Res.string.auto_scroll_speed),
                        summary = stringResource(Res.string.auto_scroll_speed_summary),
                        state = autoScrollSpeedSliderState,
                        valueText = { value ->
                            screensPerMinute.replace(VALUE_PLACEHOLDER, value.roundToInt().toString())
                        },
                        valueRange = autoScrollSpeedRange,
                        steps = READER_AUTO_SCROLL_SPEED_RANGE.count() - 2,
                        onValueCommitted = { value ->
                            saveReaderSetting("readerAutoScrollSpeed", JsonPrimitive(value.roundToInt()))
                        },
                    )
                    SettingsSlider(
                        title = stringResource(Res.string.the_number_of_pic_in_screen_for_landscape_only_gallery_mode),
                        state = readerScreenPicNumberForLandscapeSliderState,
                        valueText = { value -> value.roundToInt().toString() },
                        valueRange = 1f..5f,
                        steps = 3,
                        onValueCommitted = { value ->
                            saveReaderSetting("readerScreenPicNumberForLandscape", JsonPrimitive(value.roundToInt()))
                        },
                    )
                    SettingsSlider(
                        title = stringResource(Res.string.the_number_of_pic_in_screen_for_portrait_only_gallery_mode),
                        state = readerScreenPicNumberForPortraitSliderState,
                        valueText = { value -> value.roundToInt().toString() },
                        valueRange = 1f..5f,
                        steps = 3,
                        onValueCommitted = { value ->
                            saveReaderSetting("readerScreenPicNumberForPortrait", JsonPrimitive(value.roundToInt()))
                        },
                    )
                    SettingsSwitch(
                        stringResource(Res.string.show_single_image_on_first_page),
                        stringResource(Res.string.only_applies_when_multiple_images_are_shown),
                        settings.showSingleImageOnFirstPage,
                    ) { update("showSingleImageOnFirstPage", JsonPrimitive(it)) }
                    SettingsSlider(
                        title = stringResource(Res.string.mouse_scroll_speed),
                        state = readerScrollSpeedSliderState,
                        valueText = { value -> "${(value * 2).roundToInt() / 2.0}x" },
                        valueRange = 0.5f..3f,
                        steps = 4,
                        onValueCommitted = { value ->
                            saveReaderSetting("readerScrollSpeed", JsonPrimitive(value.toDouble()))
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.interaction)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitch(
                        stringResource(Res.string.tap_to_turn_pages),
                        stringResource(Res.string.tap_screen_areas_to_turn_pages),
                        settings.enableTapToTurnPages,
                    ) {
                        update("enableTapToTurnPages", JsonPrimitive(it))
                    }
                    if (settings.enableTapToTurnPages) {
                        ReaderTapZoneSettings(settings) { preset, customZones ->
                            scope.launch {
                                container.settingsStore.update { current ->
                                    val withZones =
                                        customZones?.let { zones ->
                                            current.withReaderSetting(
                                                "readerTapZones",
                                                AppJson.encodeToJsonElement(ReaderTapZones.serializer(), zones),
                                                comicId,
                                                sourceKey,
                                            )
                                        } ?: current
                                    withZones.withReaderSetting(
                                        "readerTapZonePreset",
                                        JsonPrimitive(preset.storageValue),
                                        comicId,
                                        sourceKey,
                                    )
                                }
                            }
                        }
                        SettingsSwitch(
                            stringResource(Res.string.reverse_tap_to_turn_pages),
                            stringResource(Res.string.swap_previous_and_next_tap_areas),
                            settings.reverseTapToTurnPages,
                        ) {
                            update("reverseTapToTurnPages", JsonPrimitive(it))
                        }
                    }
                    SettingsSwitch(
                        stringResource(Res.string.page_animation),
                        stringResource(Res.string.animate_page_transitions),
                        settings.enablePageAnimation,
                    ) {
                        update("enablePageAnimation", JsonPrimitive(it))
                    }
                    SettingsSwitch(
                        stringResource(Res.string.double_tap_to_zoom),
                        stringResource(Res.string.zoom_the_current_image),
                        settings.enableDoubleTapToZoom,
                    ) {
                        update("enableDoubleTapToZoom", JsonPrimitive(it))
                    }
                    SettingsSwitch(
                        stringResource(Res.string.long_press_to_zoom),
                        stringResource(Res.string.temporarily_zoom_the_current_image),
                        settings.enableLongPressToZoom,
                    ) {
                        update("enableLongPressToZoom", JsonPrimitive(it))
                    }
                    val zoomPositionValues = listOf("center", "press")
                    AppDropdownPreference(
                        items =
                            listOf(
                                stringResource(Res.string.screen_center),
                                stringResource(Res.string.press_position),
                            ),
                        selectedIndex = zoomPositionValues.indexOf(settings.longPressZoomPosition).coerceAtLeast(0),
                        title = stringResource(Res.string.long_press_zoom_position),
                        onSelectedIndexChange = { index ->
                            update("longPressZoomPosition", JsonPrimitive(zoomPositionValues[index]))
                        },
                    )
                    if (container.platformServices.platform == AppPlatform.Android) {
                        SettingsSwitch(
                            stringResource(Res.string.turn_page_by_volume_keys),
                            stringResource(Res.string.available_while_the_reader_is_open),
                            settings.enableTurnPageByVolumeKey,
                        ) {
                            update("enableTurnPageByVolumeKey", JsonPrimitive(it))
                        }
                    }
                    val quickCollectValues = listOf("No", "DoubleTap", "Swipe")
                    AppDropdownPreference(
                        items = quickCollectValues.map { value -> localizedString(value.quickCollectTranslationKey()) },
                        selectedIndex = quickCollectValues.indexOf(settings.quickCollectImage).coerceAtLeast(0),
                        title = stringResource(Res.string.quick_collect_image),
                        onSelectedIndexChange = { index ->
                            update("quickCollectImage", JsonPrimitive(quickCollectValues[index]))
                        },
                    )
                    if (
                        onOpenKeyBindings != null && comicId == null && sourceKey == null &&
                        container.platformServices.platform != AppPlatform.Android
                    ) {
                        ArrowPreference(
                            title = stringResource(Res.string.keyboard_shortcuts),
                            onClick = onOpenKeyBindings,
                        )
                    }
                }
            }
            item { SectionTitle(stringResource(Res.string.display)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    AppDropdownPreference(
                        items = readerBackgroundLabels(),
                        selectedIndex =
                            READER_BACKGROUND_VALUES.indexOf(settings.readerBackgroundMode).coerceAtLeast(0),
                        title = stringResource(Res.string.reader_background),
                        onSelectedIndexChange = { index ->
                            update("readerBackgroundMode", JsonPrimitive(READER_BACKGROUND_VALUES[index]))
                        },
                    )
                    ReaderNightFilterPreferences(
                        settings = settings,
                        intensityState = nightFilterIntensitySliderState,
                        onSetting = ::saveReaderSetting,
                        update = ::update,
                    )
                    ReaderPageMarginPreference(
                        state = pageMarginSliderState,
                        summary = stringResource(Res.string.gallery_only),
                        onSetting = ::saveReaderSetting,
                    )
                    SettingsSwitch(
                        stringResource(Res.string.wide_pages_alone),
                        stringResource(Res.string.only_applies_when_multiple_images_are_shown),
                        settings.readerWidePageAlone,
                    ) {
                        update("readerWidePageAlone", JsonPrimitive(it))
                    }
                    SettingsSwitch(
                        stringResource(Res.string.limit_image_width),
                        stringResource(Res.string.when_using_continuous_top_to_bottom_mode),
                        settings.limitImageWidth,
                    ) {
                        update("limitImageWidth", JsonPrimitive(it))
                    }
                    SettingsSwitch(
                        stringResource(Res.string.display_time_battery_info_in_reader),
                        stringResource(Res.string.show_reader_status_information),
                        settings.enableClockAndBatteryInfoInReader,
                    ) {
                        update("enableClockAndBatteryInfoInReader", JsonPrimitive(it))
                    }
                    if (container.platformServices.platform == AppPlatform.Android) {
                        SettingsSwitch(
                            stringResource(Res.string.show_system_status_bar),
                            stringResource(Res.string.keep_the_platform_status_bar_visible),
                            settings.showSystemStatusBar,
                        ) {
                            update("showSystemStatusBar", JsonPrimitive(it))
                        }
                    }
                    SettingsSwitch(
                        stringResource(Res.string.show_page_number),
                        stringResource(Res.string.show_the_current_and_total_page),
                        settings.showPageNumberInReader,
                    ) {
                        update("showPageNumberInReader", JsonPrimitive(it))
                    }
                    SettingsSwitch(
                        stringResource(Res.string.reader_information_background),
                        stringResource(Res.string.show_a_background_behind_page_numbers_and_status_information),
                        settings.showReaderInfoBackground,
                    ) {
                        update("showReaderInfoBackground", JsonPrimitive(it))
                    }
                    SettingsSwitch(
                        stringResource(Res.string.show_chapter_comments),
                        stringResource(Res.string.show_comments_from_the_reader),
                        settings.showChapterComments,
                    ) {
                        update("showChapterComments", JsonPrimitive(it))
                        if (!it) update("showChapterCommentsAtEnd", JsonPrimitive(false))
                    }
                    if (
                        settings.showChapterComments &&
                        ReaderMode.fromStorageValue(settings.readerMode) in
                        setOf(ReaderMode.GalleryLeftToRight, ReaderMode.GalleryRightToLeft)
                    ) {
                        SettingsSwitch(
                            stringResource(Res.string.show_comments_at_chapter_end),
                            stringResource(Res.string.append_chapter_comments_after_the_final_page),
                            settings.showChapterCommentsAtEnd,
                        ) {
                            update("showChapterCommentsAtEnd", JsonPrimitive(it))
                        }
                    }
                    SettingsSlider(
                        title = stringResource(Res.string.comment_font_size),
                        state = commentFontSizeSliderState,
                        valueText = { value -> value.roundToInt().toString() },
                        valueRange = 12f..24f,
                        steps = 11,
                        onValueCommitted = { value ->
                            saveReaderSetting("commentFontSize", JsonPrimitive(value.roundToInt().toDouble()))
                        },
                    )
                    SettingsSwitch(
                        stringResource(Res.string.reverse_default_chapter_order),
                        stringResource(Res.string.reverse_chapters_in_details_and_reader),
                        settings.reverseChapterOrder,
                    ) {
                        update("reverseChapterOrder", JsonPrimitive(it))
                    }
                }
            }
            if (comicId == null) {
                item { SectionTitle(stringResource(Res.string.custom_image_processing)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SettingsSwitch(
                            stringResource(Res.string.enable),
                            stringResource(Res.string.run_the_javascript_image_processor_after_downloading),
                            globalSettings.enableCustomImageProcessing,
                        ) { enabled ->
                            scope.launch {
                                container.settingsStore.update { it.copy(enableCustomImageProcessing = enabled) }
                            }
                        }
                        SettingsInputCard(
                            title = stringResource(Res.string.custom_image_processing),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            endActions = {
                                if (canSaveCustomImageProcessing) {
                                    IconButton(onClick = ::saveCustomImageProcessing) {
                                        Icon(
                                            MiuixIcons.Symbol.Ok.vector,
                                            contentDescription = stringResource(Res.string.save),
                                        )
                                    }
                                }
                            },
                        ) {
                            TextField(
                                state = customImageProcessing,
                                modifier = Modifier.fillMaxWidth(),
                                label = stringResource(Res.string.javascript),
                                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 10),
                                textStyle = MiuixTheme.textStyles.body2.copy(fontFamily = FontFamily.Monospace),
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GeneralSettingsPage(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenReadingStatistics: (() -> Unit)? = null,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val availableAppUpdate by container.appUpdateService.availableUpdate.collectAsState()
    val scope = rememberSettingsCoroutineScope()
    val listState = rememberSettingsListState()
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRetention by remember { mutableStateOf<Int?>(null) }
    var checkingAppUpdate by remember { mutableStateOf(false) }
    var checkingSourceUpdates by remember { mutableStateOf(false) }
    val languageValues = listOf("system", "zh_CN", "zh_TW", "en_US")
    val languageLabels =
        mapOf(
            "system" to "System",
            "zh_CN" to "Simplified Chinese",
            "zh_TW" to "Traditional Chinese",
            "en_US" to "English",
        )
    val initialPages = listOf("Home", "Favorites", "Explore", "Categories")

    fun setRetention(days: Int) {
        pendingRetention = null
        scope.launch {
            container.settingsStore.update { current -> current.copy(historyRetentionDays = days) }
            if (days > 0) {
                val threshold = Clock.System.now().toEpochMilliseconds() - days * 24L * 60L * 60L * 1_000L
                container.database.history.clearBefore(threshold)
            }
            message = getString(Res.string.settings_saved)
        }
    }

    AppFeedbackEffect(message) { message = null }
    AppConfirmDialog(
        show = pendingRetention != null,
        title = stringResource(Res.string.auto_clear_history),
        message = stringResource(Res.string.history_retention_delete_confirmation, pendingRetention ?: 0),
        destructive = true,
        onDismissRequest = { pendingRetention = null },
        onConfirm = { pendingRetention?.let(::setRetention) },
    )

    PageScaffold(
        title = stringResource(Res.string.application_settings),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item { SectionTitle(stringResource(Res.string.user)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    AppDropdownPreference(
                        items = languageValues.map { value -> localizedString(languageLabels[value] ?: "System") },
                        selectedIndex = languageValues.indexOf(settings.language).coerceAtLeast(0),
                        title = stringResource(Res.string.language),
                        onSelectedIndexChange = { index ->
                            scope.launch {
                                container.settingsStore.update {
                                    it.copy(language = languageValues[index])
                                }
                            }
                        },
                    )
                    AppDropdownPreference(
                        items = initialPages.map { page -> localizedString(page) },
                        selectedIndex = settings.initialPage.toIntOrNull()?.coerceIn(initialPages.indices) ?: 0,
                        title = stringResource(Res.string.initial_page),
                        onSelectedIndexChange = { index ->
                            scope.launch {
                                container.settingsStore.update { it.copy(initialPage = index.toString()) }
                            }
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.maintenance)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitch(
                        title = stringResource(Res.string.check_for_updates_on_startup),
                        summary = stringResource(Res.string.check_application_releases),
                        checked = settings.checkUpdateOnStart,
                    ) { checked ->
                        scope.launch { container.settingsStore.update { it.copy(checkUpdateOnStart = checked) } }
                    }
                    ArrowPreference(
                        modifier = Modifier.focusSetting(stringResource(Res.string.check_for_updates)),
                        title =
                            if (checkingAppUpdate) {
                                localizedString(
                                    "Checking updates",
                                )
                            } else {
                                stringResource(Res.string.check_for_updates)
                            },
                        enabled = !checkingAppUpdate,
                        summary =
                            availableAppUpdate?.let { update ->
                                stringResource(Res.string.new_version_available_version, update.version)
                            } ?: stringResource(Res.string.check_application_releases),
                        onClick = {
                            if (checkingAppUpdate) return@ArrowPreference
                            checkingAppUpdate = true
                            scope.launch {
                                try {
                                    message = trText("Checking updates")
                                    message =
                                        when (val result = container.appUpdateService.check()) {
                                            is AppResult.Success -> {
                                                result.value?.let { update ->
                                                    trText(
                                                        "New version available: @version",
                                                        "version" to update.version,
                                                    )
                                                } ?: trText("No new version available")
                                            }

                                            is AppResult.Failure -> {
                                                result.message
                                            }
                                        }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    AppLogger.warning("GeneralSettings", "Update check failed", error)
                                    message = error.message ?: trText("Failed")
                                } finally {
                                    checkingAppUpdate = false
                                }
                            }
                        },
                    )
                    availableAppUpdate?.let { update ->
                        ArrowPreference(
                            modifier = Modifier.focusSetting(stringResource(Res.string.open_release_page)),
                            title = stringResource(Res.string.open_release_page),
                            summary = update.name ?: update.version,
                            onClick = { container.platformServices.openUrl(update.releaseUrl) },
                        )
                    }
                    ArrowPreference(
                        modifier = Modifier.focusSetting(stringResource(Res.string.check_comic_source_updates)),
                        title =
                            if (checkingSourceUpdates) {
                                localizedString(
                                    "Checking updates",
                                )
                            } else {
                                stringResource(Res.string.check_comic_source_updates)
                            },
                        enabled = !checkingSourceUpdates,
                        summary = stringResource(Res.string.check_now_2ce5dd),
                        onClick = {
                            if (checkingSourceUpdates) return@ArrowPreference
                            checkingSourceUpdates = true
                            scope.launch {
                                try {
                                    message = trText("Checking updates")
                                    val catalogs = container.sourceService.refreshRepositories()
                                    val failures = catalogs.mapNotNull { it.error }
                                    val available =
                                        trText(
                                            "Updates available: @count",
                                            "count" to container.sourceService.availableUpdates.value.size,
                                        )
                                    message = (listOf(available) + failures).joinToString("\n")
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    AppLogger.warning("GeneralSettings", "Update check failed", error)
                                    message = error.message ?: trText("Failed")
                                } finally {
                                    checkingSourceUpdates = false
                                }
                            }
                        },
                    )
                    val retentionValues =
                        (listOf(0, 7, 14, 30, 90, 182) + settings.historyRetentionDays).distinct().sorted()
                    AppDropdownPreference(
                        items =
                            retentionValues.map { days ->
                                if (days ==
                                    0
                                ) {
                                    stringResource(Res.string.disabled)
                                } else {
                                    stringResource(Res.string.keep_for_days_days, days)
                                }
                            },
                        selectedIndex = retentionValues.indexOf(settings.historyRetentionDays).coerceAtLeast(0),
                        title = stringResource(Res.string.auto_clear_history),
                        onSelectedIndexChange = { index ->
                            val days = retentionValues[index]
                            if (requiresHistoryRetentionConfirmation(settings.historyRetentionDays, days)) {
                                pendingRetention = days
                            } else {
                                setRetention(days)
                            }
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.reading_statistics)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitch(
                        title = stringResource(Res.string.reading_stats_record),
                        checked = !settings.readingStatisticsPaused,
                    ) { checked ->
                        scope.launch { container.settingsStore.update { it.copy(readingStatisticsPaused = !checked) } }
                    }
                    onOpenReadingStatistics?.let { open ->
                        ArrowPreference(title = stringResource(Res.string.reading_stats_view), onClick = open)
                    }
                }
            }
        }
    }
}

private suspend fun trText(
    key: String,
    vararg parameters: Pair<String, Any?>,
): String = getLocalizedString(key, parameters.toMap())

@Composable
fun NetworkSettingsPage(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenRepositories: () -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val proxy = remember(settings.proxy) { TextFieldState(settings.proxy) }
    val dnsOverrides =
        remember(settings.dnsOverrides) {
            TextFieldState(settings.dnsOverrides.entries.joinToString("\n") { (host, address) -> "$host=$address" })
        }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var cacheUsedBytes by remember { mutableStateOf<Long?>(null) }
    var cacheRevision by remember { mutableIntStateOf(0) }
    val scope = rememberSettingsCoroutineScope()
    LaunchedEffect(cacheRevision) {
        cacheUsedBytes =
            runCatching { withContext(Dispatchers.Default) { container.database.cache.totalSize() } }.getOrNull()
    }
    val downloadThreadsSliderState = rememberSettingsSliderState(settings.downloadThreads.toFloat(), scope)
    val listState = rememberSettingsListState()
    val normalizedProxy =
        proxy.text
            .toString()
            .trim()
            .ifBlank { "system" }
    val dnsDraft = remember(dnsOverrides.text) { parseDnsOverridesDraft(dnsOverrides.text.toString()) }
    val canSaveNetworkSettings =
        dnsDraft.invalidLine != null ||
            normalizedProxy != settings.proxy ||
            dnsDraft.values != settings.dnsOverrides

    fun saveNetworkSettings() {
        if (!canSaveNetworkSettings) return
        scope.launch {
            val invalidLine = dnsDraft.invalidLine
            if (invalidLine != null) {
                message = getString(Res.string.invalid_dns_override_line, invalidLine)
                return@launch
            }
            container.settingsStore.update {
                it.copy(
                    proxy = normalizedProxy,
                    dnsOverrides = dnsDraft.values,
                    enableDnsOverrides =
                        if (dnsDraft.values != it.dnsOverrides) dnsDraft.values.isNotEmpty() else it.enableDnsOverrides,
                )
            }
            message = getString(Res.string.network_settings_saved)
        }
    }

    AppFeedbackEffect(message) { message = null }
    AppConfirmDialog(
        show = confirmClearCache,
        title = stringResource(Res.string.clear_cache),
        message = stringResource(Res.string.clear_all_cached_images),
        destructive = true,
        confirmText = stringResource(Res.string.clear),
        onDismissRequest = { confirmClearCache = false },
        onConfirm = {
            confirmClearCache = false
            scope.launch {
                runCatching {
                    clearImageCache(
                        container.fileSystem,
                        container.platformServices.paths.cacheDirectory,
                        container.database.cache,
                    )
                }.onSuccess {
                    clearResolvedImageModels()
                    message = getString(Res.string.cache_cleared)
                    cacheRevision++
                }.onFailure { throwable ->
                    cacheRevision++
                    AppLogger.warning("Cache", "Failed to clear cache", throwable)
                    message =
                        getString(Res.string.some_cache_files_could_not_be_cleared_error, throwable.message.orEmpty())
                }
            }
        },
    )
    PageScaffold(
        title = stringResource(Res.string.network_and_storage),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item { SectionTitle(stringResource(Res.string.network)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsInputCard(
                        title = stringResource(Res.string.network_settings),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                        endActions = {
                            if (canSaveNetworkSettings) {
                                IconButton(onClick = ::saveNetworkSettings) {
                                    Icon(
                                        MiuixIcons.Symbol.Ok.vector,
                                        contentDescription = stringResource(Res.string.save),
                                    )
                                }
                            }
                        },
                    ) {
                        TextField(
                            state = proxy,
                            modifier = Modifier.fillMaxWidth().focusSetting(stringResource(Res.string.proxy)),
                            label = stringResource(Res.string.proxy_system_direct_host_port),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        )
                        TextField(
                            state = dnsOverrides,
                            modifier = Modifier.fillMaxWidth().focusSetting(stringResource(Res.string.dns_overrides)),
                            label = stringResource(Res.string.dns_overrides_one_host_address_per_line),
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 8),
                            textStyle = MiuixTheme.textStyles.body2.copy(fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        )
                    }
                    ArrowPreference(
                        title = stringResource(Res.string.source_repositories),
                        onClick = onOpenRepositories,
                    )
                    SettingsSwitch(
                        stringResource(Res.string.ignore_invalid_certificates),
                        stringResource(Res.string.use_only_temporarily_on_a_trusted_network),
                        settings.ignoreBadCertificate,
                    ) { value ->
                        scope.launch { container.settingsStore.update { it.copy(ignoreBadCertificate = value) } }
                    }
                    SettingsSwitch(
                        stringResource(Res.string.server_name_indication),
                        stringResource(Res.string.send_the_requested_host_name_during_tls_negotiation),
                        settings.sni,
                    ) { value ->
                        scope.launch { container.settingsStore.update { it.copy(sni = value) } }
                    }
                    SettingsSwitch(
                        stringResource(Res.string.webdav_proxy),
                        stringResource(Res.string.use_the_configured_proxy_for_sync_and_backup),
                        settings.webdavProxyEnabled,
                    ) { value ->
                        scope.launch { container.settingsStore.update { it.copy(webdavProxyEnabled = value) } }
                    }
                }
            }
            item { SectionTitle(stringResource(Res.string.downloads_and_cache)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsSlider(
                        title = stringResource(Res.string.download_threads),
                        state = downloadThreadsSliderState,
                        valueText = { value -> value.roundToInt().toString() },
                        valueRange = 1f..32f,
                        steps = 30,
                        onValueCommitted = { value ->
                            container.settingsStore.update { it.copy(downloadThreads = value.roundToInt()) }
                        },
                    )
                    val cacheValues =
                        (listOf(256, 512, 1_024, 2_048, 4_096) + settings.cacheSize).distinct().sorted()
                    AppDropdownPreference(
                        items = cacheValues.map { value -> "$value MB" },
                        selectedIndex = cacheValues.indexOf(settings.cacheSize).coerceAtLeast(0),
                        title = stringResource(Res.string.cache_limit),
                        onSelectedIndexChange = { index ->
                            scope.launch {
                                container.settingsStore.update {
                                    it.copy(cacheSize = cacheValues[index])
                                }
                            }
                        },
                    )
                    ArrowPreference(
                        modifier = Modifier.focusSetting(stringResource(Res.string.storage_path_for_local_comics)),
                        title = stringResource(Res.string.storage_path_for_local_comics),
                        summary = container.localLibrary.rootDirectory.toString(),
                        onClick = {
                            scope.launch {
                                val selected = container.platformServices.pickWritableDirectory()
                                if (selected != null) {
                                    message = getString(Res.string.moving_local_comics)
                                    container.downloadManager.pauseAllAndAwait()
                                    when (
                                        val result =
                                            moveLocalLibrary(
                                                fileSystem = container.fileSystem,
                                                paths = container.platformServices.paths,
                                                localLibrary = container.localLibrary,
                                                localComics = container.database.localComics,
                                                history = container.database.history,
                                                favorites = container.database.favorites,
                                                readLater = container.database.readLater,
                                                downloads = container.database.downloads,
                                                newRoot = selected,
                                            )
                                    ) {
                                        is AppResult.Success -> {
                                            container.platformServices.prepareLocalLibraryDirectory(selected)
                                            message =
                                                getString(
                                                    Res.string.local_library_updated_moved_moved_missing_missing,
                                                    result.value.moved,
                                                    result.value.missing,
                                                )
                                        }

                                        is AppResult.Failure -> {
                                            AppLogger.warning(
                                                "LocalLibrary",
                                                "Failed to move the local library",
                                                result.throwable,
                                            )
                                            message = result.message
                                        }
                                    }
                                }
                            }
                        },
                    )
                    BasicComponent(
                        modifier = Modifier.focusSetting(stringResource(Res.string.clear_cache)),
                        title = stringResource(Res.string.clear_cache),
                        summary = cacheUsedBytes?.let { stringResource(Res.string.cache_used, formatCacheSize(it)) },
                        endActions = {
                            IconButton(onClick = { confirmClearCache = true }) {
                                Icon(
                                    MiuixIcons.Symbol.Delete.vector,
                                    contentDescription = stringResource(Res.string.clear),
                                )
                            }
                        },
                        onClick = { confirmClearCache = true },
                    )
                }
            }
        }
    }
}

@Composable
fun AppearanceSettingsPage(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val scope = rememberSettingsCoroutineScope()
    val comicTileScaleSliderState = rememberSettingsSliderState(settings.comicTileScale.toFloat(), scope)
    val listState = rememberSettingsListState()
    val paletteValues =
        listOf(
            "tonalSpot",
            "neutral",
            "vibrant",
            "expressive",
            "rainbow",
            "fruitSalad",
            "monochrome",
            "fidelity",
            "content",
        )
    val paletteLabels =
        listOf(
            stringResource(Res.string.tonal_spot),
            stringResource(Res.string.neutral),
            stringResource(Res.string.vibrant),
            stringResource(Res.string.expressive),
            stringResource(Res.string.rainbow),
            stringResource(Res.string.fruit_salad),
            stringResource(Res.string.monochrome),
            stringResource(Res.string.fidelity),
            stringResource(Res.string.content),
        )
    PageScaffold(
        title = stringResource(Res.string.appearance),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item { SectionTitle(stringResource(Res.string.theme)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    val themeModeValues = listOf("system", "light", "dark")
                    AppDropdownPreference(
                        items =
                            themeModeValues.map { value ->
                                localizedString(value.replaceFirstChar(Char::uppercase))
                            },
                        selectedIndex = themeModeValues.indexOf(settings.themeMode).coerceAtLeast(0),
                        title = stringResource(Res.string.theme_mode),
                        onSelectedIndexChange = { index ->
                            scope.launch {
                                container.settingsStore.update {
                                    it.copy(themeMode = themeModeValues[index])
                                }
                            }
                        },
                    )
                    val dynamicColorActive =
                        settings.dynamicColorEnabled && container.platformServices.supportsDynamicColors
                    if (container.platformServices.supportsDynamicColors) {
                        SettingsSwitch(
                            title = stringResource(Res.string.dynamic_color),
                            summary = stringResource(Res.string.use_wallpaper_colors_on_supported_android_versions),
                            checked = settings.dynamicColorEnabled,
                        ) { checked ->
                            scope.launch {
                                container.settingsStore.update { it.copy(dynamicColorEnabled = checked) }
                            }
                        }
                    }
                    if (!dynamicColorActive) {
                        val colorValues =
                            listOf("white", "red", "pink", "purple", "green", "orange", "blue")
                        val selectedColor = if (settings.color == "system") "blue" else settings.color
                        AppDropdownPreference(
                            items =
                                colorValues.map { value ->
                                    localizedString(
                                        when (value) {
                                            "white" -> "Default"
                                            else -> value.replaceFirstChar(Char::uppercase)
                                        },
                                    )
                                },
                            selectedIndex = colorValues.indexOf(selectedColor).coerceAtLeast(0),
                            title = stringResource(Res.string.theme_color),
                            onSelectedIndexChange = { index ->
                                scope.launch {
                                    container.settingsStore.update { it.copy(color = colorValues[index]) }
                                }
                            },
                        )
                    }
                    if (usesMonetColors(settings.color, dynamicColorActive)) {
                        AppDropdownPreference(
                            items = paletteLabels,
                            selectedIndex = paletteValues.indexOf(settings.themePaletteStyle).coerceAtLeast(0),
                            title = stringResource(Res.string.palette_style),
                            summary = stringResource(Res.string.choose_how_theme_colors_are_generated),
                            onSelectedIndexChange = { index ->
                                scope.launch {
                                    container.settingsStore.update {
                                        it.copy(themePaletteStyle = paletteValues[index])
                                    }
                                }
                            },
                        )
                        AppDropdownPreference(
                            items = listOf("2025", "2021"),
                            selectedIndex = if (settings.themeColorSpec == "2021") 1 else 0,
                            title = stringResource(Res.string.color_specification),
                            summary = stringResource(Res.string.choose_the_color_generation_specification),
                            onSelectedIndexChange = { index ->
                                scope.launch {
                                    container.settingsStore.update {
                                        it.copy(themeColorSpec = if (index == 0) "2025" else "2021")
                                    }
                                }
                            },
                        )
                    }
                    if (container.platformServices.supportsBlurEffects) {
                        SettingsSwitch(
                            title = stringResource(Res.string.blur_effects),
                            summary = stringResource(Res.string.blur_navigation_and_elevated_surfaces_when_supported),
                            checked = settings.blurEffectsEnabled,
                        ) { checked ->
                            scope.launch {
                                container.settingsStore.update { it.copy(blurEffectsEnabled = checked) }
                            }
                        }
                    }
                }
            }
            item { SectionTitle(stringResource(Res.string.comic_display)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    val tileModeValues = listOf("brief", "detailed")
                    AppDropdownPreference(
                        items = listOf(stringResource(Res.string.brief), stringResource(Res.string.detailed)),
                        selectedIndex = tileModeValues.indexOf(settings.comicDisplayMode).coerceAtLeast(0),
                        title = stringResource(Res.string.display_mode_of_comic_tile),
                        onSelectedIndexChange = { index ->
                            scope.launch {
                                container.settingsStore.update {
                                    it.copy(comicDisplayMode = tileModeValues[index])
                                }
                            }
                        },
                    )
                    SettingsSlider(
                        title = stringResource(Res.string.size_of_comic_tile),
                        state = comicTileScaleSliderState,
                        valueText = { value -> "${(value * 100).roundToInt()}%" },
                        valueRange = 0.5f..1.5f,
                        steps = 9,
                        onValueCommitted = { value ->
                            container.settingsStore.update { it.copy(comicTileScale = value.toDouble()) }
                        },
                    )
                    val listModeValues = listOf("continuous", "paging")
                    AppDropdownPreference(
                        items = listOf(stringResource(Res.string.continuous), stringResource(Res.string.paging)),
                        selectedIndex = listModeValues.indexOf(settings.comicListDisplayMode).coerceAtLeast(0),
                        title = stringResource(Res.string.display_mode_of_comic_list),
                        onSelectedIndexChange = { index ->
                            scope.launch {
                                container.settingsStore.update {
                                    it.copy(comicListDisplayMode = listModeValues[index])
                                }
                            }
                        },
                    )
                    SettingsSwitch(
                        stringResource(Res.string.show_favorite_status_on_comic_tile),
                        stringResource(Res.string.show_a_bookmark_badge_for_local_favorites),
                        settings.showFavoriteStatusOnTile,
                    ) { checked ->
                        scope.launch { container.settingsStore.update { it.copy(showFavoriteStatusOnTile = checked) } }
                    }
                }
            }
        }
    }
}

private fun ReaderMode.translationKey(): String =
    when (this) {
        ReaderMode.GalleryLeftToRight -> "Gallery (Left to Right)"
        ReaderMode.GalleryRightToLeft -> "Gallery (Right to Left)"
        ReaderMode.GalleryTopToBottom -> "Gallery (Top to Bottom)"
        ReaderMode.ContinuousTopToBottom -> "Continuous (Top to Bottom)"
        ReaderMode.ContinuousLeftToRight -> "Continuous (Left to Right)"
        ReaderMode.ContinuousRightToLeft -> "Continuous (Right to Left)"
        ReaderMode.Webtoon -> "Webtoon"
    }

private fun String.quickCollectTranslationKey(): String =
    when (this) {
        "DoubleTap" -> "Double Tap"
        "Swipe" -> "Swipe"
        else -> "Not enable"
    }

internal fun formatCacheSize(bytes: Long): String =
    when {
        bytes >= 1_073_741_824L -> "${(bytes * 10 / 1_073_741_824L) / 10.0} GB"
        bytes >= 1_048_576L -> "${bytes / 1_048_576L} MB"
        bytes >= 1_024L -> "${bytes / 1_024L} KB"
        else -> "$bytes B"
    }

/** Formats a slider label once per composition instead of inside the non-composable label callback. */
private const val VALUE_PLACEHOLDER = "{value}"
