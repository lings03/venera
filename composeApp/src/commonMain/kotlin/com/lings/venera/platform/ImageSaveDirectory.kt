package com.lings.venera.platform

import com.lings.venera.core.runCleanup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer

internal suspend fun saveImageToLocalDirectory(
    directory: String,
    suggestedName: String,
    bytes: ByteArray,
    fileSystem: FileSystem = FileSystem.SYSTEM,
): String =
    withContext(Dispatchers.IO) {
        val parent = directory.toPath()
        require(fileSystem.metadata(parent).isDirectory) { "The image save directory is unavailable" }
        require(suggestedName.isNotBlank() && suggestedName !in setOf(".", ".."))
        require('/' !in suggestedName && '\\' !in suggestedName)
        val stem = suggestedName.substringBeforeLast('.', suggestedName)
        val extension = suggestedName.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var destination = parent / suggestedName
        var suffix = 1
        while (fileSystem.exists(destination)) {
            destination = parent / "$stem (${suffix++})$extension"
        }
        // Exclusive creation also protects an existing file if another save wins the race.
        val sink = fileSystem.sink(destination, mustCreate = true)
        try {
            sink.buffer().use { it.write(bytes) }
        } catch (throwable: Throwable) {
            throwable.runCleanup { fileSystem.delete(destination) }
            throw throwable
        }
        destination.toString()
    }
