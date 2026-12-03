package com.lings.venera.settings

import com.lings.venera.core.AppJson
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

fun AppSettings.effectiveReaderSettings(
    comicId: String?,
    sourceKey: String?,
): AppSettings {
    val base = AppJson.encodeToJsonElement(AppSettings.serializer(), this).jsonObject
    val device = deviceReaderOverrides().readerValues()
    val source = sourceReaderOverrides(sourceKey).readerValues()
    val comic = comicReaderOverrides(comicId, sourceKey).readerValues()
    return AppJson
        .decodeFromJsonElement(
            AppSettings.serializer(),
            JsonObject(base + device + source + comic),
        ).normalized()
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
    val base = AppJson.encodeToJsonElement(AppSettings.serializer(), this).jsonObject
    return AppJson.decodeFromJsonElement(AppSettings.serializer(), JsonObject(base + (key to value))).normalized()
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
): Map<String, JsonElement> =
    if (isComicReaderSettingsEnabled(comicId, sourceKey)) {
        comicSpecificSettings[comicSettingsKey(requireNotNull(comicId), requireNotNull(sourceKey))].orEmpty()
    } else {
        emptyMap()
    }

private fun Map<String, JsonElement>.enabled(): Boolean =
    (get(ENABLED_KEY) as? JsonPrimitive)?.booleanOrNull == true

private fun Map<String, JsonElement>.readerValues(): Map<String, JsonElement> =
    filterKeys { it != ENABLED_KEY && it != TITLE_KEY }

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
