package com.lings.venera.settings

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Serialized setting names also understood by older clients' comma-separated exclusions. */
internal enum class SyncExclusionCategory(
    val fields: Set<String>,
) {
    Appearance(
        setOf(
            "comicDisplayMode",
            "explorePageDisplayModes",
            "favoriteFolderDisplayModes",
            "homeSectionModes",
            "comicTileScale",
            "color",
            "theme_mode",
            "themePaletteStyle",
            "themeColorSpec",
            "language",
            "dynamicColorEnabled",
            "blurEffectsEnabled",
            "bottomNavigationStyle",
            "comicListDisplayMode",
            "imageFavoritesDisplayType",
        ),
    ),
    Reading(
        setOf(
            "autoPageTurningInterval",
            "readerMode",
            "readerScreenPicNumberForLandscape",
            "readerScreenPicNumberForPortrait",
            "enableTapToTurnPages",
            "reverseTapToTurnPages",
            "enablePageAnimation",
            "enableLongPressToZoom",
            "longPressZoomPosition",
            "limitImageWidth",
            "enableTurnPageByVolumeKey",
            "enableClockAndBatteryInfoInReader",
            "quickCollectImage",
            "enableCustomImageProcessing",
            "customImageProcessing",
            "preloadImageCount",
            "readerPreloadScope",
            "showPageNumberInReader",
            "showReaderInfoBackground",
            "readerBackgroundMode",
            "showSingleImageOnFirstPage",
            "enableDoubleTapToZoom",
            "reverseChapterOrder",
            "chapterOrders",
            "showSystemStatusBar",
            "comicSpecificSettings",
            "sourceSpecificSettings",
            "deviceSpecificSettings",
            "readerScrollSpeed",
            "showChapterComments",
            "showChapterCommentsAtEnd",
            "commentFontSize",
            "readerNightFilter",
            "readerNightFilterIntensity",
            "readerNightFilterDarkModeOnly",
            "readerPageMargin",
            "readerWidePageAlone",
            "readerPairingShifts",
            "readerTapZonePreset",
            "readerTapZones",
            "detectLongStripComics",
            "readerAutoScrollSpeed",
        ),
    ),
    Downloads(setOf("cacheSize", "downloadThreads", "readerImageSaveDirectory")),
    Network(setOf("proxy", "webdavProxyEnabled", "enableDnsOverrides", "dnsOverrides", "sni", "ignoreBadCertificate")),
    Browsing(
        setOf(
            "explore_pages",
            "categories",
            "searchSources",
            "historyRetentionDays",
            "blockedWords",
            "blockedTags",
            "blockedCommentWords",
            "defaultSearchTarget",
            "autoAddLanguageFilter",
            "comicSourceListUrl",
            "comicSourceRepositories",
            "comicSourceRepositoriesMigrated",
            "initialPage",
            "checkUpdateOnStart",
        ),
    ),
    Favorites(
        setOf(
            "newFavoriteAddTo",
            "moveFavoriteAfterRead",
            "favorites",
            "showFavoriteStatusOnTile",
            "quickFavorite",
            "onClickFavorite",
            "followUpdatesFolder",
            "followUpdatesFolders",
            "followUpdatesAllFolders",
            "followUpdatesIntervalHours",
            "localFavoritesFirst",
            "autoCloseFavoritePanel",
            "autoFavoriteCover",
            "showImageFavoritesChart",
        ),
    ),

    // `readingStatistics` stands for the statistics section of the snapshot, not a setting.
    ReadingStatistics(setOf(SyncExclusions.READING_STATISTICS, "readingStatisticsPaused")),
    SearchHistory(setOf("searchHistory")),
}

internal object SyncExclusions {
    const val SEARCH_HISTORY = "searchHistory"
    const val READING_STATISTICS = "readingStatistics"

    // These are local even when no optional category is selected. In particular, selecting or
    // clearing categories must never opt WebDAV passwords or device security settings into sync.
    val alwaysExcludedFields =
        setOf(
            "proxy",
            "authorizationRequired",
            "customImageProcessing",
            "webdav",
            "webdavProxyEnabled",
            "backupWebdav",
            "backupWebdavPath",
            "disableSyncFields",
            "deviceId",
            "readerImageSaveDirectory",
            "lastSyncTime",
            "imageFavoritesDisplayType",
            "commentFontSize",
            // Key bindings follow the keyboard in front of this device.
            "readerKeyBindings",
        )

    fun parse(value: String): Set<String> =
        value
            .split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .toSet()

    fun excludedFields(value: String): Set<String> = alwaysExcludedFields + expandedOptionalFields(value)

    private fun expandedOptionalFields(value: String): Set<String> {
        val explicit = parse(value)
        // The original field represented the complete follow-up scope. Keep that existing local
        // choice effective after migration to multi-folder scope and automatic-check settings.
        val legacyFollowUpdates =
            if ("followUpdatesFolder" in explicit) {
                setOf(
                    "followUpdatesFolder",
                    "followUpdatesFolders",
                    "followUpdatesAllFolders",
                    "followUpdatesIntervalHours",
                )
            } else {
                emptySet()
            }
        val legacyRepositories =
            if ("comicSourceListUrl" in explicit) {
                setOf("comicSourceRepositories", "comicSourceRepositoriesMigrated")
            } else {
                emptySet()
            }
        // Existing clients persisted a category as its complete list of fields.
        // A partial selection must not silently opt the new home layout out.
        val legacyAppearance =
            if (explicit.containsAll(SyncExclusionCategory.Appearance.fields - "homeSectionModes")) {
                setOf("homeSectionModes")
            } else {
                emptySet()
            }
        return explicit + legacyFollowUpdates + legacyRepositories + legacyAppearance
    }

    fun isSearchHistoryExcluded(value: String): Boolean = SEARCH_HISTORY in parse(value)

    fun isReadingStatisticsExcluded(value: String): Boolean = READING_STATISTICS in parse(value)

    fun selectedCount(value: String, category: SyncExclusionCategory): Int {
        val excluded = expandedOptionalFields(value)
        return category.fields.count(excluded::contains)
    }

    fun isSelected(value: String, category: SyncExclusionCategory): Boolean =
        expandedOptionalFields(value).containsAll(category.fields)

    fun setSelected(value: String, category: SyncExclusionCategory, selected: Boolean): String {
        val current = parse(value)
        val updated = if (selected) current + category.fields else current - category.fields
        return updated.joinToString(",")
    }

    fun snapshot(
        settings: AppSettings,
        searchHistory: List<SearchHistoryEntry>,
        unavailableFields: Set<String> = emptySet(),
    ): JsonObject {
        val excluded = excludedFields(settings.disableSyncFields) + unavailableFields
        val encoded = SettingsCodec.encodeForSync(settings)
        return buildJsonObject {
            put("settings", JsonObject(encoded.filterKeys { it !in excluded }))
            if (SEARCH_HISTORY !in excluded) {
                // The legacy keyword list stays so older builds keep syncing; newer ones read the entries.
                put(SearchHistoryCodec.LEGACY_KEY, SearchHistoryCodec.legacyArray(searchHistory))
                put(SearchHistoryCodec.ENTRIES_KEY, SearchHistoryCodec.entriesArray(searchHistory))
            }
        }
    }

    fun incomingSearchHistory(
        snapshot: JsonObject,
        current: List<SearchHistoryEntry>,
        exclusions: String,
    ): List<SearchHistoryEntry> {
        // Omitted means not shared, not "clear this device". An explicit empty array still clears
        // history when this device participates, preserving compatibility with existing snapshots.
        if (isSearchHistoryExcluded(exclusions)) return current
        return SearchHistoryCodec.read(snapshot) ?: current
    }
}
