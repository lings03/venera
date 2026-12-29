package com.lings.venera.ui.pages

import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.about
import com.lings.venera.generated.resources.aggregated_search_sources
import com.lings.venera.generated.resources.appearance
import com.lings.venera.generated.resources.application_lock
import com.lings.venera.generated.resources.application_settings
import com.lings.venera.generated.resources.auto_clear_history
import com.lings.venera.generated.resources.auto_close_favorite_panel
import com.lings.venera.generated.resources.auto_favorite_cover
import com.lings.venera.generated.resources.auto_language_filters
import com.lings.venera.generated.resources.auto_page_turning_interval
import com.lings.venera.generated.resources.auto_scroll_speed
import com.lings.venera.generated.resources.auto_sync_data
import com.lings.venera.generated.resources.backup_and_webdav
import com.lings.venera.generated.resources.blocked_tags
import com.lings.venera.generated.resources.blur_effects
import com.lings.venera.generated.resources.cache_limit
import com.lings.venera.generated.resources.category_pages
import com.lings.venera.generated.resources.check_comic_source_updates
import com.lings.venera.generated.resources.check_for_updates
import com.lings.venera.generated.resources.check_for_updates_on_startup
import com.lings.venera.generated.resources.clear_cache
import com.lings.venera.generated.resources.click_favorite_item
import com.lings.venera.generated.resources.color_specification
import com.lings.venera.generated.resources.comic_archive
import com.lings.venera.generated.resources.comic_archive_backup
import com.lings.venera.generated.resources.comic_display
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.comment_font_size
import com.lings.venera.generated.resources.comment_keyword_blocking
import com.lings.venera.generated.resources.content
import com.lings.venera.generated.resources.content_and_favorites
import com.lings.venera.generated.resources.custom_image_processing
import com.lings.venera.generated.resources.data
import com.lings.venera.generated.resources.data_sync
import com.lings.venera.generated.resources.debug
import com.lings.venera.generated.resources.default_search_target
import com.lings.venera.generated.resources.detect_long_strip_comics
import com.lings.venera.generated.resources.device
import com.lings.venera.generated.resources.display
import com.lings.venera.generated.resources.display_mode_of_comic_list
import com.lings.venera.generated.resources.display_mode_of_comic_tile
import com.lings.venera.generated.resources.display_time_battery_info_in_reader
import com.lings.venera.generated.resources.dns_overrides
import com.lings.venera.generated.resources.double_tap_to_zoom
import com.lings.venera.generated.resources.download_threads
import com.lings.venera.generated.resources.downloads_and_cache
import com.lings.venera.generated.resources.dynamic_color
import com.lings.venera.generated.resources.enable_device_specific_settings
import com.lings.venera.generated.resources.explore_pages
import com.lings.venera.generated.resources.export_app_data
import com.lings.venera.generated.resources.filters
import com.lings.venera.generated.resources.ignore_invalid_certificates
import com.lings.venera.generated.resources.image_favorites
import com.lings.venera.generated.resources.image_favorites_statistics_type
import com.lings.venera.generated.resources.import_app_data
import com.lings.venera.generated.resources.import_previous_version_data
import com.lings.venera.generated.resources.initial_page
import com.lings.venera.generated.resources.interaction
import com.lings.venera.generated.resources.keyboard_shortcuts
import com.lings.venera.generated.resources.keyword_blocking
import com.lings.venera.generated.resources.language
import com.lings.venera.generated.resources.layout
import com.lings.venera.generated.resources.limit_image_width
import com.lings.venera.generated.resources.local_favorites
import com.lings.venera.generated.resources.logs
import com.lings.venera.generated.resources.long_press_to_zoom
import com.lings.venera.generated.resources.long_press_zoom_position
import com.lings.venera.generated.resources.maintenance
import com.lings.venera.generated.resources.mouse_scroll_speed
import com.lings.venera.generated.resources.move_favorite_after_read
import com.lings.venera.generated.resources.network
import com.lings.venera.generated.resources.network_and_storage
import com.lings.venera.generated.resources.network_favorite_pages
import com.lings.venera.generated.resources.new_favorite_position
import com.lings.venera.generated.resources.night_filter
import com.lings.venera.generated.resources.night_filter_dark_mode_only
import com.lings.venera.generated.resources.night_filter_intensity
import com.lings.venera.generated.resources.number_of_images_preloaded
import com.lings.venera.generated.resources.page_animation
import com.lings.venera.generated.resources.page_margins
import com.lings.venera.generated.resources.palette_style
import com.lings.venera.generated.resources.previous_version_data
import com.lings.venera.generated.resources.proxy
import com.lings.venera.generated.resources.quick_collect_image
import com.lings.venera.generated.resources.quick_favorite
import com.lings.venera.generated.resources.reader_background
import com.lings.venera.generated.resources.reader_image_save_directory
import com.lings.venera.generated.resources.reader_information_background
import com.lings.venera.generated.resources.reader_preload_scope
import com.lings.venera.generated.resources.reader_settings
import com.lings.venera.generated.resources.reading_mode
import com.lings.venera.generated.resources.reading_statistics
import com.lings.venera.generated.resources.reading_stats_record
import com.lings.venera.generated.resources.reading_stats_view
import com.lings.venera.generated.resources.reverse_default_chapter_order
import com.lings.venera.generated.resources.reverse_tap_to_turn_pages
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.search_sources
import com.lings.venera.generated.resources.server_name_indication
import com.lings.venera.generated.resources.settings
import com.lings.venera.generated.resources.settings_blur_keywords
import com.lings.venera.generated.resources.settings_filter_keywords
import com.lings.venera.generated.resources.settings_preload_keywords
import com.lings.venera.generated.resources.settings_reading_keywords
import com.lings.venera.generated.resources.settings_sync_keywords
import com.lings.venera.generated.resources.settings_tap_keywords
import com.lings.venera.generated.resources.settings_theme_keywords
import com.lings.venera.generated.resources.show_chapter_comments
import com.lings.venera.generated.resources.show_comments_at_chapter_end
import com.lings.venera.generated.resources.show_favorite_status_on_comic_tile
import com.lings.venera.generated.resources.show_image_favorites_statistics
import com.lings.venera.generated.resources.show_local_favorites_first
import com.lings.venera.generated.resources.show_page_number
import com.lings.venera.generated.resources.show_single_image_on_first_page
import com.lings.venera.generated.resources.show_system_status_bar
import com.lings.venera.generated.resources.size_of_comic_tile
import com.lings.venera.generated.resources.source_repositories
import com.lings.venera.generated.resources.special_settings
import com.lings.venera.generated.resources.storage_path_for_local_comics
import com.lings.venera.generated.resources.sync_archive_settings
import com.lings.venera.generated.resources.sync_exclusions_title
import com.lings.venera.generated.resources.tap_to_turn_pages
import com.lings.venera.generated.resources.the_number_of_pic_in_screen_for_landscape_only_gallery_mode
import com.lings.venera.generated.resources.the_number_of_pic_in_screen_for_portrait_only_gallery_mode
import com.lings.venera.generated.resources.theme
import com.lings.venera.generated.resources.theme_color
import com.lings.venera.generated.resources.theme_mode
import com.lings.venera.generated.resources.turn_page_by_volume_keys
import com.lings.venera.generated.resources.user
import com.lings.venera.generated.resources.webdav_connection
import com.lings.venera.generated.resources.webdav_proxy
import com.lings.venera.generated.resources.wide_pages_alone
import com.lings.venera.model.ReaderMode
import com.lings.venera.platform.AppPlatform
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.effectiveReaderSettings
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.AppRoute.ContentSettingsDestination
import com.lings.venera.usesMonetColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

internal class SettingResult(
    val title: String,
    val path: String,
    val route: AppRoute,
    aliases: String = "",
) {
    private val keywords = "$title $aliases".lowercase()
    private val searchable = "$keywords ${path.lowercase()}"
    private val name = title.lowercase()

    fun rank(terms: List<String>): Int? {
        if (terms.any { it !in searchable }) return null
        return when {
            terms.size == 1 && name == terms.first() -> 0
            terms.all { it in name } -> 1
            terms.any { it in keywords } -> 2
            else -> 3
        }
    }
}

private val whitespace = Regex("\\s+")

internal fun settingTerms(query: String): List<String> =
    query
        .trim()
        .lowercase()
        .split(whitespace)
        .filter(String::isNotBlank)
        .distinct()

internal fun List<SettingResult>.matchingSettings(terms: List<String>): List<SettingResult> {
    if (terms.isEmpty()) return emptyList()
    val ranked = mapNotNull { result -> result.rank(terms)?.let { rank -> rank to result } }.sortedBy { it.first }
    // Searching for a section alone is useful. Once a control matches, avoid
    // filling the list with unrelated neighbours that only share its section.
    val includeSection = ranked.firstOrNull()?.first == 3
    return ranked.takeWhile { includeSection || it.first < 3 }.map { it.second }
}

private class SettingDefinition(
    val label: StringResource,
    val parent: StringResource,
    val heading: StringResource?,
    val destination: AppRoute,
    val section: Int? = null,
    val aliases: String = "",
    val keywords: StringResource? = null,
)

// Resolve translated UI labels only while searching. Never index stored field
// values (credentials, URLs, directories, scripts or the user's browsing data).
internal suspend fun settingsIndex(
    settings: AppSettings,
    platform: AppPlatform,
    dynamicColors: Boolean,
    blur: Boolean,
): List<SettingResult> {
    val definitions = mutableListOf<SettingDefinition>()
    val root = Res.string.settings
    var page: AppRoute = AppRoute.Settings
    var pageTitle = root
    var section = -1
    var heading: StringResource? = null

    fun link(label: StringResource, destination: AppRoute, aliases: String = "") {
        definitions += SettingDefinition(label, pageTitle, heading, destination, aliases = aliases)
    }

    fun page(label: StringResource, destination: AppRoute) {
        definitions += SettingDefinition(label, root, null, destination)
        page = destination
        pageTitle = label
        heading = null
        section = -1
    }

    fun group(label: StringResource) {
        section++
        heading = label
    }

    fun field(label: StringResource, aliases: String = "", keywords: StringResource? = null) {
        definitions += SettingDefinition(label, pageTitle, heading, page, section, aliases, keywords)
    }

    link(Res.string.comic_source, AppRoute.Sources)
    link(Res.string.special_settings, AppRoute.SpecialReaderSettings)
    link(Res.string.application_lock, AppRoute.AppLock, "pin")
    link(Res.string.logs, AppRoute.Logs)
    link(Res.string.debug, AppRoute.Debug)
    link(Res.string.about, AppRoute.About)

    page(Res.string.appearance, AppRoute.AppearanceSettings)
    group(Res.string.theme)
    field(Res.string.theme_mode, keywords = Res.string.settings_theme_keywords)
    val dynamic = dynamicColors && settings.dynamicColorEnabled
    if (dynamicColors) field(Res.string.dynamic_color)
    if (!dynamic) field(Res.string.theme_color)
    if (usesMonetColors(settings.color, dynamic)) {
        field(Res.string.palette_style)
        field(Res.string.color_specification)
    }
    if (blur) field(Res.string.blur_effects, keywords = Res.string.settings_blur_keywords)
    group(Res.string.comic_display)
    field(Res.string.display_mode_of_comic_tile)
    field(Res.string.size_of_comic_tile)
    field(Res.string.display_mode_of_comic_list)
    field(Res.string.show_favorite_status_on_comic_tile)

    val reader = settings.effectiveReaderSettings(comicId = null, sourceKey = null)
    page(Res.string.reader_settings, AppRoute.ReaderSettings)
    group(Res.string.device)
    field(Res.string.enable_device_specific_settings)
    group(Res.string.save_image)
    field(Res.string.reader_image_save_directory)
    group(Res.string.layout)
    field(Res.string.reading_mode, keywords = Res.string.settings_reading_keywords)
    field(Res.string.detect_long_strip_comics)
    field(Res.string.number_of_images_preloaded, keywords = Res.string.settings_preload_keywords)
    field(Res.string.reader_preload_scope, keywords = Res.string.settings_preload_keywords)
    field(Res.string.auto_page_turning_interval)
    field(Res.string.auto_scroll_speed)
    field(Res.string.the_number_of_pic_in_screen_for_landscape_only_gallery_mode)
    field(Res.string.the_number_of_pic_in_screen_for_portrait_only_gallery_mode)
    field(Res.string.show_single_image_on_first_page)
    field(Res.string.mouse_scroll_speed)
    group(Res.string.interaction)
    field(Res.string.tap_to_turn_pages, keywords = Res.string.settings_tap_keywords)
    if (reader.enableTapToTurnPages) field(Res.string.reverse_tap_to_turn_pages)
    field(Res.string.page_animation)
    field(Res.string.double_tap_to_zoom)
    field(Res.string.long_press_to_zoom)
    field(Res.string.long_press_zoom_position)
    if (platform == AppPlatform.Android) field(Res.string.turn_page_by_volume_keys)
    field(Res.string.quick_collect_image)
    if (platform != AppPlatform.Android) link(Res.string.keyboard_shortcuts, AppRoute.ReaderKeyBindings)
    group(Res.string.display)
    field(Res.string.reader_background)
    field(Res.string.night_filter, keywords = Res.string.settings_filter_keywords)
    if (reader.readerNightFilter != "off") {
        field(Res.string.night_filter_intensity)
        field(Res.string.night_filter_dark_mode_only)
    }
    field(Res.string.page_margins)
    field(Res.string.wide_pages_alone)
    field(Res.string.limit_image_width)
    field(Res.string.display_time_battery_info_in_reader)
    if (platform == AppPlatform.Android) field(Res.string.show_system_status_bar)
    field(Res.string.show_page_number)
    field(Res.string.reader_information_background)
    field(Res.string.show_chapter_comments)
    if (reader.showChapterComments &&
        ReaderMode.fromStorageValue(reader.readerMode) in
        setOf(ReaderMode.GalleryLeftToRight, ReaderMode.GalleryRightToLeft)
    ) {
        field(Res.string.show_comments_at_chapter_end)
    }
    field(Res.string.comment_font_size)
    field(Res.string.reverse_default_chapter_order)
    group(Res.string.custom_image_processing)
    field(Res.string.custom_image_processing, "javascript js")

    page(Res.string.application_settings, AppRoute.GeneralSettings)
    group(Res.string.user)
    field(Res.string.language)
    field(Res.string.initial_page)
    group(Res.string.maintenance)
    field(Res.string.check_for_updates_on_startup)
    field(Res.string.check_for_updates)
    field(Res.string.check_comic_source_updates)
    field(Res.string.auto_clear_history)
    group(Res.string.reading_statistics)
    field(Res.string.reading_stats_record)
    link(Res.string.reading_stats_view, AppRoute.ReadingStatistics)

    page(Res.string.content_and_favorites, AppRoute.ContentSettings)
    group(Res.string.content)
    link(Res.string.explore_pages, AppRoute.ContentSettingsDetail(ContentSettingsDestination.ExplorePages))
    link(Res.string.category_pages, AppRoute.ContentSettingsDetail(ContentSettingsDestination.CategoryPages))
    link(Res.string.network_favorite_pages, AppRoute.ContentSettingsDetail(ContentSettingsDestination.FavoritePages))
    group(Res.string.aggregated_search_sources)
    link(Res.string.search_sources, AppRoute.ContentSettingsDetail(ContentSettingsDestination.SearchSources))
    field(Res.string.default_search_target)
    field(Res.string.auto_language_filters)
    group(Res.string.local_favorites)
    field(Res.string.show_local_favorites_first)
    field(Res.string.auto_close_favorite_panel)
    field(Res.string.auto_favorite_cover)
    field(Res.string.new_favorite_position)
    field(Res.string.move_favorite_after_read)
    field(Res.string.quick_favorite)
    field(Res.string.click_favorite_item)
    group(Res.string.image_favorites)
    field(Res.string.show_image_favorites_statistics)
    field(Res.string.image_favorites_statistics_type)
    group(Res.string.filters)
    link(Res.string.keyword_blocking, AppRoute.ContentSettingsDetail(ContentSettingsDestination.BlockedWords))
    link(Res.string.blocked_tags, AppRoute.ContentSettingsDetail(ContentSettingsDestination.BlockedTags))
    link(
        Res.string.comment_keyword_blocking,
        AppRoute.ContentSettingsDetail(ContentSettingsDestination.BlockedCommentWords),
    )

    page(Res.string.network_and_storage, AppRoute.NetworkSettings)
    group(Res.string.network)
    field(Res.string.proxy, "proxy")
    field(Res.string.dns_overrides, "dns")
    link(Res.string.source_repositories, AppRoute.SourceRepositories)
    field(Res.string.ignore_invalid_certificates, "https ssl tls")
    field(Res.string.server_name_indication, "sni")
    field(Res.string.webdav_proxy)
    group(Res.string.downloads_and_cache)
    field(Res.string.download_threads)
    field(Res.string.cache_limit)
    field(Res.string.storage_path_for_local_comics)
    field(Res.string.clear_cache)

    page(Res.string.backup_and_webdav, AppRoute.Backup)
    group(Res.string.data)
    field(Res.string.export_app_data)
    field(Res.string.import_app_data)
    group(Res.string.previous_version_data)
    field(Res.string.import_previous_version_data)
    group(Res.string.data_sync)
    field(Res.string.webdav_connection, keywords = Res.string.settings_sync_keywords)
    field(Res.string.sync_exclusions_title)
    field(Res.string.auto_sync_data)
    group(Res.string.comic_archive_backup)
    field(Res.string.comic_archive)
    field(Res.string.sync_archive_settings)
    // One loop resolves shared translations once per index with a bounded
    // number of suspension points even as new fields are added.
    val text = mutableMapOf<StringResource, String>()

    suspend fun label(key: StringResource) = text.getOrPut(key) { getString(key) }
    return definitions.map { entry ->
        val title = label(entry.label)
        val parent = label(entry.parent)
        val path = entry.heading?.let { "$parent  ›  ${label(it)}" } ?: parent
        val route = entry.section?.let { AppRoute.Setting(entry.destination, it, title) } ?: entry.destination
        val aliases = entry.keywords?.let { label(it) } ?: entry.aliases
        SettingResult(title, path, route, aliases)
    }
}
