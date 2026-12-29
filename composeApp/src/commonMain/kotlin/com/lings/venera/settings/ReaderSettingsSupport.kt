package com.lings.venera.settings

import com.lings.venera.core.double
import com.lings.venera.core.int
import com.lings.venera.core.obj
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

fun AppSettings.effectiveReaderSettings(
    comicId: String?,
    sourceKey: String?,
): AppSettings {
    if (deviceSpecificSettings.isEmpty() && sourceSpecificSettings.isEmpty() && comicSpecificSettings.isEmpty()) {
        return this
    }
    val resolved =
        applyReaderOverrides(deviceReaderOverrides())
            .applyReaderOverrides(sourceReaderOverrides(sourceKey))
            .applyReaderOverrides(comicReaderOverrides(comicId, sourceKey))
    return if (resolved === this) this else resolved.normalizedReaderFields()
}

fun AppSettings.isDeviceReaderSettingsEnabled(): Boolean =
    deviceId.isNotBlank() && deviceSpecificSettings[deviceId]?.enabled() == true

fun AppSettings.isSourceReaderSettingsEnabled(sourceKey: String?): Boolean =
    sourceKey != null && sourceSpecificSettings[sourceKey]?.enabled() == true

fun AppSettings.withSourceReaderSettingsEnabled(
    sourceKey: String,
    enabled: Boolean,
): AppSettings {
    val current = sourceSpecificSettings[sourceKey].orEmpty()
    return copy(
        sourceSpecificSettings =
            sourceSpecificSettings + (sourceKey to (current + (ENABLED_KEY to JsonPrimitive(enabled)))),
    )
}

fun AppSettings.isComicReaderSettingsEnabled(
    comicId: String?,
    sourceKey: String?,
): Boolean =
    comicId != null && sourceKey != null &&
        comicSpecificSettings[comicSettingsKey(comicId, sourceKey)]?.enabled() == true

fun AppSettings.withDeviceReaderSettingsEnabled(enabled: Boolean): AppSettings {
    if (deviceId.isBlank()) return this
    val current = deviceSpecificSettings[deviceId].orEmpty()
    return copy(
        deviceSpecificSettings =
            deviceSpecificSettings + (deviceId to (current + (ENABLED_KEY to JsonPrimitive(enabled)))),
    )
}

fun AppSettings.withComicReaderSettingsEnabled(
    comicId: String,
    sourceKey: String,
    enabled: Boolean,
    comicTitle: String? = null,
): AppSettings {
    val key = comicSettingsKey(comicId, sourceKey)
    val current = comicSpecificSettings[key].orEmpty()
    val title = comicTitle?.takeIf { it.isNotBlank() }?.let { mapOf(TITLE_KEY to JsonPrimitive(it)) }.orEmpty()
    return copy(
        comicSpecificSettings =
            comicSpecificSettings + (key to (current + title + (ENABLED_KEY to JsonPrimitive(enabled)))),
    )
}

fun AppSettings.withReaderSetting(
    key: String,
    value: JsonElement,
    comicId: String? = null,
    sourceKey: String? = null,
): AppSettings {
    if (isComicReaderSettingsEnabled(comicId, sourceKey)) {
        val mapKey = comicSettingsKey(requireNotNull(comicId), requireNotNull(sourceKey))
        val current = comicSpecificSettings[mapKey].orEmpty()
        return copy(comicSpecificSettings = comicSpecificSettings + (mapKey to (current + (key to value))))
    }
    if (isSourceReaderSettingsEnabled(sourceKey)) {
        val mapKey = requireNotNull(sourceKey)
        val current = sourceSpecificSettings[mapKey].orEmpty()
        return copy(sourceSpecificSettings = sourceSpecificSettings + (mapKey to (current + (key to value))))
    }
    if (isDeviceReaderSettingsEnabled()) {
        val current = deviceSpecificSettings[deviceId].orEmpty()
        return copy(deviceSpecificSettings = deviceSpecificSettings + (deviceId to (current + (key to value))))
    }
    return applyReaderOverrides(mapOf(key to value)).normalizedReaderFields()
}

fun AppSettings.clearDeviceReaderSettings(): AppSettings =
    copy(deviceSpecificSettings = deviceSpecificSettings - deviceId)

fun AppSettings.clearSourceReaderSettings(sourceKey: String): AppSettings =
    copy(sourceSpecificSettings = sourceSpecificSettings - sourceKey)

fun AppSettings.clearComicReaderSettings(
    comicId: String,
    sourceKey: String,
): AppSettings = copy(comicSpecificSettings = comicSpecificSettings - comicSettingsKey(comicId, sourceKey))

private fun AppSettings.deviceReaderOverrides(): Map<String, JsonElement> =
    if (isDeviceReaderSettingsEnabled()) deviceSpecificSettings[deviceId].orEmpty() else emptyMap()

private fun AppSettings.sourceReaderOverrides(sourceKey: String?): Map<String, JsonElement> =
    if (isSourceReaderSettingsEnabled(sourceKey)) sourceSpecificSettings[sourceKey].orEmpty() else emptyMap()

private fun AppSettings.comicReaderOverrides(
    comicId: String?,
    sourceKey: String?,
): Map<String, JsonElement> {
    if (comicId == null || sourceKey == null || comicSpecificSettings.isEmpty()) return emptyMap()
    return comicSpecificSettings[comicSettingsKey(comicId, sourceKey)]?.takeIf { it.enabled() }.orEmpty()
}

private fun Map<String, JsonElement>.enabled(): Boolean = boolean(ENABLED_KEY) == true

private fun Map<String, JsonElement>.boolean(key: String): Boolean? = (get(key) as? JsonPrimitive)?.compatibleBoolean()

private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

/**
 * Read only settings that the reader can write. Older scopes can contain fields from unrelated
 * screens or values with an incompatible type. Inherit those from the preceding layer and keep
 * the original map untouched for the client that wrote it.
 */
private fun AppSettings.applyReaderOverrides(fields: Map<String, JsonElement>): AppSettings {
    if (fields.isEmpty() || fields.keys.all { it == ENABLED_KEY || it == TITLE_KEY }) return this
    val values = JsonObject(fields)
    val zones = values.obj("readerTapZones")
    return copy(
        readerMode = values.string("readerMode") ?: readerMode,
        detectLongStripComics = values.boolean("detectLongStripComics") ?: detectLongStripComics,
        preloadImageCount = values.int("preloadImageCount") ?: preloadImageCount,
        readerPreloadScope = values.string("readerPreloadScope") ?: readerPreloadScope,
        autoPageTurningInterval = values.int("autoPageTurningInterval") ?: autoPageTurningInterval,
        readerAutoScrollSpeed = values.int("readerAutoScrollSpeed") ?: readerAutoScrollSpeed,
        readerScreenPicNumberForLandscape =
            values.int("readerScreenPicNumberForLandscape") ?: readerScreenPicNumberForLandscape,
        readerScreenPicNumberForPortrait =
            values.int("readerScreenPicNumberForPortrait") ?: readerScreenPicNumberForPortrait,
        showSingleImageOnFirstPage = values.boolean("showSingleImageOnFirstPage") ?: showSingleImageOnFirstPage,
        readerScrollSpeed = values.double("readerScrollSpeed")?.takeIf(Double::isFinite) ?: readerScrollSpeed,
        enableTapToTurnPages = values.boolean("enableTapToTurnPages") ?: enableTapToTurnPages,
        readerTapZonePreset = values.string("readerTapZonePreset") ?: readerTapZonePreset,
        readerTapZones =
            if (zones == null) {
                readerTapZones
            } else {
                ReaderTapZones(
                    left = zones.string("left") ?: readerTapZones.left,
                    right = zones.string("right") ?: readerTapZones.right,
                    top = zones.string("top") ?: readerTapZones.top,
                    bottom = zones.string("bottom") ?: readerTapZones.bottom,
                )
            },
        reverseTapToTurnPages = values.boolean("reverseTapToTurnPages") ?: reverseTapToTurnPages,
        enablePageAnimation = values.boolean("enablePageAnimation") ?: enablePageAnimation,
        enableDoubleTapToZoom = values.boolean("enableDoubleTapToZoom") ?: enableDoubleTapToZoom,
        enableLongPressToZoom = values.boolean("enableLongPressToZoom") ?: enableLongPressToZoom,
        longPressZoomPosition = values.string("longPressZoomPosition") ?: longPressZoomPosition,
        enableTurnPageByVolumeKey = values.boolean("enableTurnPageByVolumeKey") ?: enableTurnPageByVolumeKey,
        quickCollectImage = values.string("quickCollectImage") ?: quickCollectImage,
        readerBackgroundMode = values.string("readerBackgroundMode") ?: readerBackgroundMode,
        readerNightFilter = values.string("readerNightFilter") ?: readerNightFilter,
        readerNightFilterIntensity = values.int("readerNightFilterIntensity") ?: readerNightFilterIntensity,
        readerNightFilterDarkModeOnly =
            values.boolean("readerNightFilterDarkModeOnly") ?: readerNightFilterDarkModeOnly,
        readerPageMargin = values.int("readerPageMargin") ?: readerPageMargin,
        readerWidePageAlone = values.boolean("readerWidePageAlone") ?: readerWidePageAlone,
        limitImageWidth = values.boolean("limitImageWidth") ?: limitImageWidth,
        enableClockAndBatteryInfoInReader =
            values.boolean("enableClockAndBatteryInfoInReader") ?: enableClockAndBatteryInfoInReader,
        showSystemStatusBar = values.boolean("showSystemStatusBar") ?: showSystemStatusBar,
        showPageNumberInReader = values.boolean("showPageNumberInReader") ?: showPageNumberInReader,
        showReaderInfoBackground = values.boolean("showReaderInfoBackground") ?: showReaderInfoBackground,
        showChapterComments = values.boolean("showChapterComments") ?: showChapterComments,
        showChapterCommentsAtEnd = values.boolean("showChapterCommentsAtEnd") ?: showChapterCommentsAtEnd,
        commentFontSize = values.double("commentFontSize")?.takeIf(Double::isFinite) ?: commentFontSize,
        reverseChapterOrder = values.boolean("reverseChapterOrder") ?: reverseChapterOrder,
    )
}

internal data class ReaderSettingsOverrideEntry(
    val key: String,
    val isComic: Boolean,
    val enabled: Boolean,
    val title: String? = null,
) {
    // Comic IDs can be URLs containing '@'; the source key follows the final separator.
    val comicId: String? get() = if (isComic) key.substringBeforeLast('@') else null
    val sourceKey: String get() = if (isComic) key.substringAfterLast('@', "") else key
}

internal fun AppSettings.readerSettingsOverrideEntries(): List<ReaderSettingsOverrideEntry> =
    sourceSpecificSettings.map { (key, values) ->
        ReaderSettingsOverrideEntry(key, isComic = false, enabled = values.enabled())
    } +
        comicSpecificSettings.map { (key, values) ->
            ReaderSettingsOverrideEntry(
                key,
                isComic = true,
                enabled = values.enabled(),
                title = (values[TITLE_KEY] as? JsonPrimitive)?.contentOrNull,
            )
        }

internal fun AppSettings.withReaderSettingsOverrideEnabled(
    entry: ReaderSettingsOverrideEntry,
    enabled: Boolean,
): AppSettings {
    val entries = if (entry.isComic) comicSpecificSettings else sourceSpecificSettings
    val current = entries[entry.key] ?: return this
    val updated = entries + (entry.key to (current + (ENABLED_KEY to JsonPrimitive(enabled))))
    return if (entry.isComic) copy(comicSpecificSettings = updated) else copy(sourceSpecificSettings = updated)
}

internal fun AppSettings.clearReaderSettingsOverride(entry: ReaderSettingsOverrideEntry): AppSettings =
    if (entry.isComic) {
        copy(comicSpecificSettings = comicSpecificSettings - entry.key)
    } else {
        copy(sourceSpecificSettings = sourceSpecificSettings - entry.key)
    }

/**
 * Whether the app may choose [key] for this comic on its own: the comic has no value for it yet, and
 * writing one cannot switch on a disabled set of comic settings the user left behind.
 */
internal fun AppSettings.canSetComicReaderSettingAutomatically(
    comicId: String,
    sourceKey: String,
    key: String,
): Boolean {
    val values = comicSpecificSettings[comicSettingsKey(comicId, sourceKey)] ?: return true
    return key !in values && values.enabled()
}

/** Whether an enabled source or device scope sets [key] explicitly, which counts as the user's choice. */
internal fun AppSettings.hasScopedReaderSetting(
    sourceKey: String,
    key: String,
): Boolean = key in sourceReaderOverrides(sourceKey) || key in deviceReaderOverrides()

/** Writes a comic-scoped value and enables the comic's own settings, keeping its other values. */
internal fun AppSettings.withComicReaderSetting(
    comicId: String,
    sourceKey: String,
    key: String,
    value: JsonElement,
    comicTitle: String? = null,
): AppSettings {
    val mapKey = comicSettingsKey(comicId, sourceKey)
    val current = comicSpecificSettings[mapKey].orEmpty()
    val title =
        comicTitle
            ?.takeIf { it.isNotBlank() && TITLE_KEY !in current }
            ?.let { mapOf(TITLE_KEY to JsonPrimitive(it)) }
            .orEmpty()
    return copy(
        comicSpecificSettings =
            comicSpecificSettings +
                (mapKey to (current + title + (key to value) + (ENABLED_KEY to JsonPrimitive(true)))),
    )
}

private fun comicSettingsKey(
    comicId: String,
    sourceKey: String,
): String = "$comicId@$sourceKey"

private const val ENABLED_KEY = "enabled"
private const val TITLE_KEY = "_comicTitle"
