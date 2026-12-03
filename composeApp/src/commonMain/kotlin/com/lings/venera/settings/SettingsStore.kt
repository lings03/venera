package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path
import kotlin.time.Clock

class SettingsStore(
    private val fileSystem: FileSystem,
    private val dataDirectory: Path,
) {
    private val mutex = Mutex()
    private val file = dataDirectory / "appdata.json"
    private val tempFile = dataDirectory / "appdata.json.tmp"
    private val backupFile = dataDirectory / "appdata.json.bak"

    private var rawRoot = JsonObject(emptyMap())
    private var rawSettings = JsonObject(emptyMap())

    private val mutableSettings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = mutableSettings.asStateFlow()

    private val mutableSearchHistory = MutableStateFlow<List<SearchHistoryEntry>>(emptyList())

    /** Structured history, newest first. */
    val searchHistoryEntries: StateFlow<List<SearchHistoryEntry>> = mutableSearchHistory.asStateFlow()

    /** Keywords only (distinct), the shape older builds store as `searchHistory`. */
    private val mutableKeywords = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = mutableKeywords.asStateFlow()

    private fun publishHistory(entries: List<SearchHistoryEntry>) {
        mutableSearchHistory.value = entries
        mutableKeywords.value = SearchHistoryCodec.keywords(entries)
    }

    suspend fun load() =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                fileSystem.createDirectories(dataDirectory)
                if (!fileSystem.exists(file)) {
                    if (fileSystem.exists(backupFile) && loadFrom(backupFile)) {
                        ensureDeviceId()
                        restorePrimarySafely()
                        return@withLock
                    }
                    resetToDefaults()
                    ensureDeviceId()
                    saveLocked()
                    return@withLock
                }

                if (!loadFrom(file)) {
                    val restored = fileSystem.exists(backupFile) && loadFrom(backupFile)
                    if (restored) {
                        AppLogger.warning("SettingsStore", "Recovered appdata.json from its backup")
                        ensureDeviceId()
                        restorePrimarySafely()
                        return@withLock
                    } else {
                        resetToDefaults()
                        AppLogger.error("SettingsStore", "Failed to load appdata.json; defaults are used")
                    }
                }

                if (ensureDeviceId()) saveLocked()
            }
        }

    suspend fun importFrom(path: Path): Boolean =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (!fileSystem.exists(path)) return@withLock false
                val snapshot = readFrom(path) ?: return@withLock false
                saveLocked(
                    updatedSettings = snapshot.settings.withDeviceId(),
                    updatedSearchHistory = snapshot.searchHistory,
                    updatedRawRoot = snapshot.root,
                    updatedRawSettings = snapshot.rawSettings,
                )
                true
            }
        }

    suspend fun syncSnapshot(): JsonObject =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                SyncExclusions.snapshot(mutableSettings.value, mutableSearchHistory.value)
            }
        }

    suspend fun applySyncSnapshot(snapshot: JsonObject) =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val remoteSettings = snapshot["settings"] as? JsonObject ?: JsonObject(emptyMap())
                val current = mutableSettings.value
                val excluded = SyncExclusions.excludedFields(current.disableSyncFields)
                val archiveFields = setOf("backupWebdav", "backupWebdavPath")
                val accepted =
                    remoteSettings
                        .filterKeys { key ->
                            key !in excluded && (current.backupWebdavSyncEnabled || key !in archiveFields)
                        }.toMutableMap()
                val modernFollowFields =
                    setOf("followUpdatesFolders", "followUpdatesAllFolders", "followUpdatesIntervalHours")
                if ("followUpdatesFolder" in accepted && modernFollowFields.none(remoteSettings::containsKey)) {
                    // Old clients know only the scalar scope. Its explicit presence replaces a
                    // previous multi-folder selection; omission is not a request to disable it.
                    val folder =
                        (accepted["followUpdatesFolder"] as? JsonPrimitive)
                            ?.contentOrNull
                            ?.takeIf(String::isNotBlank)
                    if ("followUpdatesFolders" !in excluded) {
                        accepted["followUpdatesFolders"] = JsonArray(listOfNotNull(folder).map(::JsonPrimitive))
                    }
                    if ("followUpdatesAllFolders" !in excluded) {
                        accepted["followUpdatesAllFolders"] = JsonPrimitive(false)
                    }
                }
                val localJson = AppJson.encodeToJsonElement(AppSettings.serializer(), current).jsonObject
                val updatedSettings =
                    AppJson
                        .decodeFromJsonElement(
                            AppSettings.serializer(),
                            JsonObject(localJson + accepted),
                        ).normalized()
                val updatedSearchHistory =
                    SyncExclusions.incomingSearchHistory(
                        snapshot,
                        mutableSearchHistory.value,
                        current.disableSyncFields,
                    )
                saveLocked(updatedSettings, updatedSearchHistory)
            }
        }

    suspend fun update(transform: (AppSettings) -> AppSettings) =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                saveLocked(updatedSettings = transform(mutableSettings.value).normalized())
            }
        }

    suspend fun addSearchHistory(
        keyword: String,
        sourceKey: String? = null,
        options: List<String> = emptyList(),
    ) = withContext(Dispatchers.Default) {
        val normalized = keyword.trim()
        if (normalized.isEmpty()) return@withContext
        mutex.withLock {
            val entry =
                SearchHistoryEntry(
                    keyword = normalized,
                    sourceKey = sourceKey?.takeIf(String::isNotBlank),
                    options = if (sourceKey.isNullOrBlank()) emptyList() else options,
                    time = Clock.System.now().toEpochMilliseconds(),
                )
            saveLocked(updatedSearchHistory = SearchHistoryCodec.add(mutableSearchHistory.value, entry))
        }
    }

    /** Removes every entry with [keyword]. */
    suspend fun removeSearchHistory(keyword: String) =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                saveLocked(updatedSearchHistory = mutableSearchHistory.value.filterNot { it.keyword == keyword })
            }
        }

    suspend fun removeSearchHistoryEntry(entry: SearchHistoryEntry) =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                saveLocked(
                    updatedSearchHistory = mutableSearchHistory.value.filterNot { it.identity == entry.identity },
                )
            }
        }

    suspend fun clearSearchHistory() =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                saveLocked(updatedSearchHistory = emptyList())
            }
        }

    suspend fun save() =
        withContext(Dispatchers.Default) {
            mutex.withLock { saveLocked() }
        }

    private fun saveLocked(
        updatedSettings: AppSettings = mutableSettings.value,
        updatedSearchHistory: List<SearchHistoryEntry> = mutableSearchHistory.value,
        updatedRawRoot: JsonObject = rawRoot,
        updatedRawSettings: JsonObject = rawSettings,
    ) {
        fileSystem.createDirectories(dataDirectory)
        val encodedSettings =
            AppJson
                .encodeToJsonElement(
                    AppSettings.serializer(),
                    updatedSettings,
                ).jsonObject
        val mergedSettings = JsonObject(updatedRawSettings + encodedSettings)
        val root =
            buildJsonObject {
                updatedRawRoot.forEach { (key, value) -> put(key, value) }
                put("settings", mergedSettings)
                put(SearchHistoryCodec.LEGACY_KEY, SearchHistoryCodec.legacyArray(updatedSearchHistory))
                put(SearchHistoryCodec.ENTRIES_KEY, SearchHistoryCodec.entriesArray(updatedSearchHistory))
            }
        fileSystem.write(tempFile) {
            writeUtf8(AppJson.encodeToString(JsonObject.serializer(), root))
        }
        replaceFileSafely(fileSystem, tempFile, file, backupFile)
        rawRoot = root
        rawSettings = mergedSettings
        // Publish only durable values. Consumers must never react to a change that failed to save.
        mutableSettings.value = updatedSettings
        publishHistory(updatedSearchHistory)
    }

    private fun restorePrimarySafely() {
        runCatching {
            val encodedSettings =
                AppJson
                    .encodeToJsonElement(
                        AppSettings.serializer(),
                        mutableSettings.value,
                    ).jsonObject
            val mergedSettings = JsonObject(rawSettings + encodedSettings)
            val root =
                buildJsonObject {
                    rawRoot.forEach { (key, value) -> put(key, value) }
                    put("settings", mergedSettings)
                    put(SearchHistoryCodec.LEGACY_KEY, SearchHistoryCodec.legacyArray(mutableSearchHistory.value))
                    put(SearchHistoryCodec.ENTRIES_KEY, SearchHistoryCodec.entriesArray(mutableSearchHistory.value))
                }
            fileSystem.write(tempFile) {
                writeUtf8(AppJson.encodeToString(JsonObject.serializer(), root))
            }
            replaceRecoveredFileSafely(fileSystem, tempFile, file)
            rawRoot = root
            rawSettings = mergedSettings
        }.onFailure { throwable ->
            AppLogger.warning("SettingsStore", "Could not restore the primary settings file", throwable)
        }
    }

    private fun resetToDefaults() {
        rawRoot = JsonObject(emptyMap())
        rawSettings = JsonObject(emptyMap())
        mutableSettings.value = AppSettings()
        publishHistory(emptyList())
    }

    private fun ensureDeviceId(): Boolean {
        if (mutableSettings.value.deviceId.isNotBlank()) return false
        mutableSettings.value = mutableSettings.value.copy(deviceId = randomUuid())
        return true
    }

    private fun loadFrom(path: Path): Boolean {
        val snapshot = readFrom(path) ?: return false
        rawRoot = snapshot.root
        rawSettings = snapshot.rawSettings
        mutableSettings.value = snapshot.settings
        publishHistory(snapshot.searchHistory)
        return true
    }

    private fun readFrom(path: Path): StoredSettings? =
        runCatching {
            val root = AppJson.parseToJsonElement(fileSystem.read(path) { readUtf8() }).jsonObject
            val settingsObject = root["settings"]?.jsonObject ?: JsonObject(emptyMap())
            val initialPage = settingsObject["initialPage"] as? JsonPrimitive
            val compatibleSettingsObject =
                if (initialPage != null && !initialPage.isString) {
                    JsonObject(settingsObject + ("initialPage" to JsonPrimitive(initialPage.content)))
                } else {
                    settingsObject
                }
            val loadedSettings =
                AppJson
                    .decodeFromJsonElement(AppSettings.serializer(), compatibleSettingsObject)
                    .normalized()
            val loadedHistory = SearchHistoryCodec.read(root).orEmpty()
            StoredSettings(root, settingsObject, loadedSettings, loadedHistory)
        }.onFailure { throwable ->
            AppLogger.warning("SettingsStore", "Failed to load ${path.name}", throwable)
        }.getOrNull()

    private data class StoredSettings(
        val root: JsonObject,
        val rawSettings: JsonObject,
        val settings: AppSettings,
        val searchHistory: List<SearchHistoryEntry>,
    )

    private fun AppSettings.withDeviceId(): AppSettings =
        if (deviceId.isBlank()) copy(deviceId = randomUuid()) else this
}

class ImplicitDataStore(
    private val fileSystem: FileSystem,
    private val dataDirectory: Path,
) {
    private val mutex = Mutex()
    private val file = dataDirectory / "implicitData.json"
    private val tempFile = dataDirectory / "implicitData.json.tmp"
    private val backupFile = dataDirectory / "implicitData.json.bak"
    private val mutableData = MutableStateFlow(JsonObject(emptyMap()))

    val data: StateFlow<JsonObject> = mutableData.asStateFlow()

    suspend fun load() =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val primaryLoaded = fileSystem.exists(file) && loadFrom(file)
                if (!primaryLoaded && fileSystem.exists(backupFile) && loadFrom(backupFile)) {
                    AppLogger.warning("ImplicitDataStore", "Recovered implicitData.json from its backup")
                    runCatching {
                        fileSystem.createDirectories(dataDirectory)
                        fileSystem.write(tempFile) {
                            writeUtf8(AppJson.encodeToString(JsonObject.serializer(), mutableData.value))
                        }
                        replaceRecoveredFileSafely(fileSystem, tempFile, file)
                    }.onFailure { throwable ->
                        AppLogger.warning("ImplicitDataStore", "Could not restore the primary data file", throwable)
                    }
                } else if (!primaryLoaded) {
                    mutableData.value = JsonObject(emptyMap())
                }
            }
        }

    suspend fun importFrom(path: Path): Boolean =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (!fileSystem.exists(path)) return@withLock false
                val imported = readFrom(path) ?: return@withLock false
                saveLocked(imported)
                true
            }
        }

    suspend fun put(key: String, value: JsonPrimitive?) =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val updatedData =
                    JsonObject(
                        if (value == null) {
                            mutableData.value - key
                        } else {
                            mutableData.value + (key to value)
                        },
                    )
                saveLocked(updatedData)
            }
        }

    suspend fun save() =
        withContext(Dispatchers.Default) {
            mutex.withLock { saveLocked() }
        }

    private fun saveLocked(updatedData: JsonObject = mutableData.value) {
        fileSystem.createDirectories(dataDirectory)
        fileSystem.write(tempFile) {
            writeUtf8(AppJson.encodeToString(JsonObject.serializer(), updatedData))
        }
        replaceFileSafely(fileSystem, tempFile, file, backupFile)
        mutableData.value = updatedData
    }

    private fun loadFrom(path: Path): Boolean {
        mutableData.value = readFrom(path) ?: return false
        return true
    }

    private fun readFrom(path: Path): JsonObject? =
        runCatching {
            AppJson.parseToJsonElement(fileSystem.read(path) { readUtf8() }).jsonObject
        }.onFailure { throwable ->
            AppLogger.warning("ImplicitDataStore", "Failed to load ${path.name}", throwable)
        }.getOrNull()
}

internal fun replaceFileSafely(
    fileSystem: FileSystem,
    temporary: Path,
    target: Path,
    backup: Path,
) {
    val hadTarget = fileSystem.exists(target)
    if (hadTarget) {
        if (fileSystem.exists(backup)) fileSystem.delete(backup)
        fileSystem.atomicMove(target, backup)
    }
    try {
        fileSystem.atomicMove(temporary, target)
    } catch (throwable: Throwable) {
        if (fileSystem.exists(target)) fileSystem.delete(target)
        if (hadTarget && fileSystem.exists(backup)) fileSystem.atomicMove(backup, target)
        throw throwable
    }
}

internal fun replaceRecoveredFileSafely(
    fileSystem: FileSystem,
    temporary: Path,
    target: Path,
) {
    if (fileSystem.exists(target)) fileSystem.delete(target)
    fileSystem.atomicMove(temporary, target)
}

private fun randomUuid(): String {
    val bytes = ByteArray(16)
    kotlin.random.Random.nextBytes(bytes)
    bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
    val hex =
        bytes.joinToString(separator = "") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
        "${hex.substring(16, 20)}-${hex.substring(20)}"
}
