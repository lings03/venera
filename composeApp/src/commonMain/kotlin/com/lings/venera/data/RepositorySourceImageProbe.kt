package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.source.SourceImageProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath

/** Fetches the image from the network (skipping the cache), then checks the stored file's header. */
class RepositorySourceImageProbe(
    private val imageRepository: ImageRepository,
    private val fileSystem: FileSystem,
) : SourceImageProbe {
    override suspend fun probe(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<String?> {
        val path =
            when (val loaded = imageRepository.probeReaderImage(sourceKey, imageKey, comicId, chapterId, 0)) {
                is AppResult.Success -> loaded.value
                is AppResult.Failure -> return loaded
            }
        return when (val check = withContext(Dispatchers.IO) { fileSystem.checkImageFile(path.toPath()) }) {
            is ImageBytesCheck.Accepted -> AppResult.Success(check.format?.name?.uppercase())
            is ImageBytesCheck.Rejected -> AppResult.Failure(check.reason)
        }
    }
}
