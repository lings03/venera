package com.lings.venera.settings

import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ReaderMode
import com.lings.venera.model.ReaderPreloadScope
import com.lings.venera.model.SameWorkLink
import com.lings.venera.model.normalizeComicCollections
import com.lings.venera.model.normalizeSameWorkLinks
import com.lings.venera.source.SourceRepository
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class AppSettings(
    val comicDisplayMode: String = "brief",
    val explorePageDisplayModes: Map<String, String> = emptyMap(),
    val favoriteFolderDisplayModes: Map<String, String> = emptyMap(),
    val comicTileScale: Double = 1.0,
    val color: String = "white",
    @SerialName("theme_mode") val themeMode: String = "system",
    val themePaletteStyle: String = "tonalSpot",
    val themeColorSpec: String = "2025",
    val newFavoriteAddTo: String = "end",
    val moveFavoriteAfterRead: String = "none",
    val proxy: String = "system",
    @SerialName("explore_pages") val explorePages: List<JsonElement> = emptyList(),
    val categories: List<JsonElement> = emptyList(),
    val favorites: List<JsonElement> = emptyList(),
    val searchSources: List<String>? = null,
    val showFavoriteStatusOnTile: Boolean = true,
    val historyRetentionDays: Int = 0,
    val blockedWords: List<String> = emptyList(),
    val blockedTags: List<String> = emptyList(),
    val blockedCommentWords: List<String> = emptyList(),
    val defaultSearchTarget: String? = null,
    val autoPageTurningInterval: Int = 5,
    val readerMode: String = "galleryLeftToRight",
    val readerImageSaveDirectory: String? = null,
    val readerScreenPicNumberForLandscape: Int = 1,
    val readerScreenPicNumberForPortrait: Int = 1,
    val enableTapToTurnPages: Boolean = true,
    val reverseTapToTurnPages: Boolean = false,
    val enablePageAnimation: Boolean = true,
    val language: String = "system",
    val cacheSize: Int = 2_048,
    val downloadThreads: Int = 5,
    val enableLongPressToZoom: Boolean = true,
    val longPressZoomPosition: String = "press",
    val checkUpdateOnStart: Boolean = false,
    val limitImageWidth: Boolean = true,
    val webdav: List<String> = emptyList(),
    val webdavProxyEnabled: Boolean = true,
    val backupWebdav: List<String> = emptyList(),
    val backupWebdavPath: String = "/venera_backup/",
    val backupWebdavSyncEnabled: Boolean = false,
    val disableSyncFields: String = "",
    val dataVersion: Int = 0,
    val lastSyncTime: Long = 0,
    val quickFavorite: String? = null,
    val enableTurnPageByVolumeKey: Boolean = true,
    val enableClockAndBatteryInfoInReader: Boolean = true,
    val quickCollectImage: String = "No",
    val authorizationRequired: Boolean = false,
    val onClickFavorite: String = "viewDetail",
    val enableDnsOverrides: Boolean = false,
    val dnsOverrides: Map<String, String> = emptyMap(),
    val enableCustomImageProcessing: Boolean = false,
    val customImageProcessing: String = DEFAULT_CUSTOM_IMAGE_PROCESSING,
    val sni: Boolean = true,
    val autoAddLanguageFilter: String = "none",
    val comicSourceListUrl: String = DEFAULT_SOURCE_LIST_URL,
    val comicSourceRepositories: List<SourceRepository> = emptyList(),
    val comicSourceRepositoriesMigrated: Boolean = false,
    val preloadImageCount: Int = 6,
    val readerPreloadScope: String = ReaderPreloadScope.PreviousAndNextChapters.storageValue,
    val followUpdatesFolder: String? = null,
    val followUpdatesFolders: List<String>? = null,
    val followUpdatesAllFolders: Boolean = false,
    val followUpdatesIntervalHours: Int = 24,
    val initialPage: String = "0",
    val bottomNavigationStyle: String = "standard",
    val comicListDisplayMode: String = "continuous",
    val showPageNumberInReader: Boolean = true,
    val showReaderInfoBackground: Boolean = false,
    val readerBackgroundMode: String = "system",
    val showSingleImageOnFirstPage: Boolean = false,
    val enableDoubleTapToZoom: Boolean = true,
    val reverseChapterOrder: Boolean = false,
    val chapterOrders: Map<String, ChapterOrderPreference> = emptyMap(),
    val sameWorkLinks: List<SameWorkLink> = emptyList(),
    val comicCollections: List<ComicCollection> = emptyList(),
    val showSystemStatusBar: Boolean = false,
    val comicSpecificSettings: Map<String, Map<String, JsonElement>> = emptyMap(),
    val sourceSpecificSettings: Map<String, Map<String, JsonElement>> = emptyMap(),
    val deviceSpecificSettings: Map<String, Map<String, JsonElement>> = emptyMap(),
    val deviceId: String = "",
    val ignoreBadCertificate: Boolean = false,
    val readerScrollSpeed: Double = 1.0,
    val localFavoritesFirst: Boolean = true,
    val autoCloseFavoritePanel: Boolean = false,
    val showChapterComments: Boolean = true,
    val showChapterCommentsAtEnd: Boolean = false,
    val commentFontSize: Double = 16.0,
    val autoFavoriteCover: Boolean = true,
    val imageFavoritesDisplayType: Int = 0,
    val showImageFavoritesChart: Boolean = true,
    val dynamicColorEnabled: Boolean = false,
    val blurEffectsEnabled: Boolean = true,
    // Reader display: night filter, paged-mode margins and spread pairing.
    val readerNightFilter: String = "off",
    val readerNightFilterIntensity: Int = DEFAULT_READER_NIGHT_FILTER_INTENSITY,
    val readerNightFilterDarkModeOnly: Boolean = false,
    val readerPageMargin: Int = 0,
    val readerWidePageAlone: Boolean = true,
    /** `comicId@sourceKey` to chapter ID to a pairing shift of 1; absent means 0. */
    val readerPairingShifts: Map<String, Map<String, Int>> = emptyMap(),
    // Reader input and automation.
    val readerTapZonePreset: String = ReaderTapPreset.Auto.storageValue,
    val readerTapZones: ReaderTapZones = ReaderTapZones(),
    /** Desktop key bindings that differ from the defaults, by [ReaderKeyAction.storageKey]. */
    val readerKeyBindings: Map<String, List<String>> = emptyMap(),
    val detectLongStripComics: Boolean = true,
    /** Continuous-mode auto scroll, in viewport lengths per minute. */
    val readerAutoScrollSpeed: Int = DEFAULT_READER_AUTO_SCROLL_SPEED,
    /** Stops recording reading time for statistics; what is recorded stays. */
    val readingStatisticsPaused: Boolean = false,
)

const val DEFAULT_READER_AUTO_SCROLL_SPEED = 8
val READER_AUTO_SCROLL_SPEED_RANGE = 1..30

fun AppSettings.normalized(): AppSettings =
    copy(
        comicDisplayMode = comicDisplayMode.canonical("brief", "detailed", "brief"),
        explorePageDisplayModes =
            explorePageDisplayModes.mapValues { (_, mode) ->
                mode.canonical("detailed", "detailed", "brief")
            },
        favoriteFolderDisplayModes =
            favoriteFolderDisplayModes.mapValues { (_, mode) ->
                mode.canonical("detailed", "detailed", "brief")
            },
        comicTileScale = comicTileScale.coerceIn(0.5, 1.5),
        color = color.canonical("white", "white", "system", "red", "pink", "purple", "green", "orange", "blue"),
        themeMode = themeMode.canonical("system", "system", "light", "dark"),
        themePaletteStyle =
            themePaletteStyle.canonical(
                "tonalSpot",
                "tonalSpot",
                "neutral",
                "vibrant",
                "expressive",
                "rainbow",
                "fruitSalad",
                "monochrome",
                "fidelity",
                "content",
            ),
        themeColorSpec = themeColorSpec.canonical("2025", "2021", "2025"),
        newFavoriteAddTo = newFavoriteAddTo.canonical("end", "start", "end"),
        moveFavoriteAfterRead = moveFavoriteAfterRead.canonical("none", "none", "start", "end"),
        proxy = proxy.normalizeProxyValue(),
        historyRetentionDays = historyRetentionDays.coerceAtLeast(0),
        blockedTags = blockedTags.map(BlockedTags::normalize).filter(String::isNotEmpty).distinct(),
        autoPageTurningInterval = autoPageTurningInterval.coerceIn(1, 20),
        readerMode =
            ReaderMode.entries
                .firstOrNull { mode -> mode.storageValue.equals(readerMode, ignoreCase = true) }
                ?.storageValue
                ?: ReaderMode.GalleryLeftToRight.storageValue,
        readerBackgroundMode = readerBackgroundMode.canonical("system", "system", "light", "dark", "gray", "sepia"),
        readerNightFilter = readerNightFilter.canonical("off", "off", "warm", "dim", "red"),
        readerNightFilterIntensity = readerNightFilterIntensity.coerceIn(0, 100),
        readerPageMargin = readerPageMargin.coerceIn(0, MAX_READER_PAGE_MARGIN),
        readerPairingShifts = readerPairingShifts.normalizePairingShifts(),
        readerScreenPicNumberForLandscape = readerScreenPicNumberForLandscape.coerceIn(1, 5),
        readerScreenPicNumberForPortrait = readerScreenPicNumberForPortrait.coerceIn(1, 5),
        language = language.normalizeLanguageValue(),
        cacheSize = cacheSize.coerceIn(128, 131_072),
        downloadThreads = downloadThreads.coerceIn(1, 32),
        sameWorkLinks = normalizeSameWorkLinks(sameWorkLinks),
        comicCollections = normalizeComicCollections(comicCollections),
        longPressZoomPosition = longPressZoomPosition.canonical("press", "press", "center"),
        quickCollectImage = quickCollectImage.canonicalQuickCollect(),
        onClickFavorite = onClickFavorite.canonical("viewDetail", "viewDetail", "read"),
        autoAddLanguageFilter =
            autoAddLanguageFilter.canonical("none", "none", "chinese", "english", "japanese"),
        followUpdatesFolders = followUpdatesFolders?.filter(String::isNotBlank)?.distinct(),
        followUpdatesIntervalHours = followUpdatesIntervalHours.takeIf { it in 1..168 } ?: 24,
        preloadImageCount = preloadImageCount.coerceIn(0, 16),
        readerPreloadScope = ReaderPreloadScope.fromStorageValue(readerPreloadScope).storageValue,
        initialPage = initialPage.toIntOrNull()?.coerceIn(0, 3)?.toString() ?: "0",
        comicListDisplayMode = comicListDisplayMode.canonical("continuous", "paging", "continuous"),
        bottomNavigationStyle =
            bottomNavigationStyle.canonical("standard", "standard", "compact", "floating"),
        readerScrollSpeed = readerScrollSpeed.coerceIn(0.5, 3.0),
        commentFontSize = commentFontSize.coerceIn(12.0, 24.0),
        imageFavoritesDisplayType = imageFavoritesDisplayType.coerceIn(0, 2),
        comicSpecificSettings = comicSpecificSettings.normalizeReaderOverrides(),
        sourceSpecificSettings = sourceSpecificSettings.normalizeReaderOverrides(),
        deviceSpecificSettings = deviceSpecificSettings.normalizeReaderOverrides(),
        readerTapZonePreset = ReaderTapPreset.fromStorageValue(readerTapZonePreset).storageValue,
        readerTapZones = readerTapZones.normalized(),
        readerKeyBindings =
            readerKeyBindings
                .filterKeys { key -> ReaderKeyAction.entries.any { it.storageKey == key } }
                .mapValues { (_, chords) -> chords.mapNotNull { ReaderKeyChord.parse(it)?.storageValue }.distinct() },
        readerAutoScrollSpeed =
            readerAutoScrollSpeed.coerceIn(READER_AUTO_SCROLL_SPEED_RANGE.first, READER_AUTO_SCROLL_SPEED_RANGE.last),
    )

internal fun AppSettings.explorePageDisplayMode(
    sourceKey: String,
    pageIndex: Int,
): String = explorePageDisplayModes[explorePageDisplayModeKey(sourceKey, pageIndex)] ?: comicDisplayMode

internal fun AppSettings.hasExplorePageDisplayMode(
    sourceKey: String,
    pageIndex: Int,
): Boolean = explorePageDisplayModeKey(sourceKey, pageIndex) in explorePageDisplayModes

internal fun AppSettings.initializeExplorePageDisplayMode(
    sourceKey: String,
    pageIndex: Int,
): AppSettings {
    val key = explorePageDisplayModeKey(sourceKey, pageIndex)
    return if (hasExplorePageDisplayMode(sourceKey, pageIndex)) {
        this
    } else {
        copy(explorePageDisplayModes = explorePageDisplayModes + (key to comicDisplayMode))
    }
}

internal fun AppSettings.toggleExplorePageDisplayMode(
    sourceKey: String,
    pageIndex: Int,
): AppSettings {
    val nextMode = if (explorePageDisplayMode(sourceKey, pageIndex) == "detailed") "brief" else "detailed"
    return copy(
        explorePageDisplayModes =
            explorePageDisplayModes + (explorePageDisplayModeKey(sourceKey, pageIndex) to nextMode),
    )
}

private fun explorePageDisplayModeKey(
    sourceKey: String,
    pageIndex: Int,
): String = "$sourceKey:$pageIndex"

internal fun AppSettings.favoriteFolderDisplayMode(folderName: String): String =
    favoriteFolderDisplayModes[folderName] ?: comicDisplayMode

internal fun AppSettings.hasFavoriteFolderDisplayMode(folderName: String): Boolean =
    folderName in favoriteFolderDisplayModes

internal fun AppSettings.initializeFavoriteFolderDisplayMode(folderName: String): AppSettings =
    if (hasFavoriteFolderDisplayMode(folderName)) {
        this
    } else {
        copy(favoriteFolderDisplayModes = favoriteFolderDisplayModes + (folderName to comicDisplayMode))
    }

internal fun AppSettings.toggleFavoriteFolderDisplayMode(folderName: String): AppSettings {
    val nextMode = if (favoriteFolderDisplayMode(folderName) == "detailed") "brief" else "detailed"
    return copy(favoriteFolderDisplayModes = favoriteFolderDisplayModes + (folderName to nextMode))
}

private fun String.canonical(
    fallback: String,
    vararg values: String,
): String = values.firstOrNull { value -> value.equals(this, ignoreCase = true) } ?: fallback

private fun String.normalizeProxyValue(): String =
    when {
        equals("system", ignoreCase = true) -> "system"
        equals("direct", ignoreCase = true) || equals("none", ignoreCase = true) -> "direct"
        else -> trim()
    }

private fun String.normalizeLanguageValue(): String =
    when (replace('_', '-').lowercase()) {
        "system" -> "system"
        "zh-cn", "zh-hans" -> "zh_CN"
        "zh-tw", "zh-hant", "zh-hk", "zh-mo" -> "zh_TW"
        "en", "en-us" -> "en_US"
        else -> "system"
    }

private fun String.canonicalQuickCollect(): String =
    when {
        equals("DoubleTap", ignoreCase = true) -> "DoubleTap"
        equals("Swipe", ignoreCase = true) -> "Swipe"
        else -> "No"
    }

private fun Map<String, Map<String, JsonElement>>.normalizeReaderOverrides(): Map<String, Map<String, JsonElement>> =
    mapValues { (_, values) ->
        values.mapValues { (key, value) ->
            val stored = (value as? JsonPrimitive)?.contentOrNull
            if (key == "readerMode" && stored != null) {
                JsonPrimitive(
                    ReaderMode.entries
                        .firstOrNull { mode -> mode.storageValue.equals(stored, ignoreCase = true) }
                        ?.storageValue
                        ?: ReaderMode.GalleryLeftToRight.storageValue,
                )
            } else {
                value
            }
        }
    }

const val DEFAULT_READER_NIGHT_FILTER_INTENSITY = 40
const val MAX_READER_PAGE_MARGIN = 20

const val DEFAULT_SOURCE_LIST_URL =
    "https://cdn.jsdelivr.net/gh/venera-app/venera-configs@main/index.json"

const val DEFAULT_CUSTOM_IMAGE_PROCESSING = """
/**
 * Process an image
 * @param image {ArrayBuffer} - The image to process
 * @param cid {string} - The comic ID
 * @param eid {string} - The episode ID
 * @param page {number} - The page number
 * @param sourceKey {string} - The source key
 * @returns {Promise<ArrayBuffer> | {image: Promise<ArrayBuffer>, onCancel: () => void}}
 */
async function processImage(image, cid, eid, page, sourceKey) {
    return image;
}
"""
