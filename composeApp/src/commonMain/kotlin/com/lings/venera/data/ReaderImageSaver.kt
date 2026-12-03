package com.lings.venera.data

import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path

class ReaderImageSaver(
    private val platformServices: PlatformServices,
    private val settingsStore: SettingsStore,
    private val fileSystem: FileSystem,
) {
    private val mutex = Mutex()

    suspend fun selectDefaultDirectory(): Boolean =
        mutex.withLock {
            val selected = platformServices.pickImageSaveDirectory() ?: return@withLock false
            settingsStore.update { it.copy(readerImageSaveDirectory = selected) }
            true
        }

    /** Null means the picker was cancelled; storage failures propagate to the reader's feedback. */
    suspend fun save(
        image: Path,
        suggestedName: String,
        mimeType: String,
        chooseDirectory: Boolean = false,
    ): String? =
        mutex.withLock {
            val defaultDirectory = settingsStore.settings.value.readerImageSaveDirectory
            val directory =
                if (chooseDirectory || defaultDirectory.isNullOrBlank()) {
                    platformServices.pickImageSaveDirectory() ?: return@withLock null
                } else {
                    defaultDirectory
                }
            // The first save establishes a default, including when it starts with a long press.
            // Later long presses only override the destination of this save.
            if (defaultDirectory.isNullOrBlank()) {
                settingsStore.update { it.copy(readerImageSaveDirectory = directory) }
            }
            val bytes = withContext(Dispatchers.IO) { fileSystem.read(image) { readByteArray() } }
            platformServices.saveImageToDirectory(directory, suggestedName, bytes, mimeType)
        }
}
