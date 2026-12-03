package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path

/** Resolve URLs through the image pipeline before calling platform file/clipboard APIs. */
internal suspend fun resolveReaderImageFile(
    imageKey: String,
    fileSystem: FileSystem,
    loadImage: suspend () -> AppResult<String>,
): Path? =
    withContext(Dispatchers.IO) {
        try {
            imageKey.localPathOrNull()?.takeIf(fileSystem::exists)
                ?: loadImage().getOrNull()?.localPathOrNull()?.takeIf(fileSystem::exists)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLogger.warning("Reader", "Could not resolve the image file", error)
            null
        }
    }
