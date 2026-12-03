package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.LocalComic
import com.lings.venera.platform.PickedFile
import okio.FileSystem
import okio.Path

interface ArchiveService {
    suspend fun importComics(files: List<PickedFile>): AppResult<List<LocalComic>>

    suspend fun importDirectories(
        directory: Path,
        multiple: Boolean,
        copyToLibrary: Boolean,
    ): AppResult<List<LocalComic>>

    suspend fun importEhViewer(
        database: PickedFile,
        downloadsDirectory: Path,
        copyToLibrary: Boolean,
    ): AppResult<List<EhViewerImportedComic>>

    suspend fun importDownloadedComic(
        file: PickedFile,
        details: ComicDetails,
    ): AppResult<LocalComic>

    suspend fun scanLocalLibrary(): AppResult<List<LocalComic>>

    suspend fun exportComicMigration(comics: List<LocalComic>): AppResult<ByteArray>

    suspend fun importComicMigration(file: PickedFile): AppResult<ComicMigrationResult>

    suspend fun exportCbz(
        comic: LocalComic,
        chapterIds: Set<String>? = null,
    ): AppResult<ByteArray>

    suspend fun exportEpub(
        comic: LocalComic,
        chapterIds: Set<String>? = null,
    ): AppResult<ByteArray>

    suspend fun exportPdf(
        comic: LocalComic,
        chapterIds: Set<String>? = null,
    ): AppResult<ByteArray>
}

data class ComicMigrationResult(
    val imported: Int,
    val skipped: Int,
    val errors: List<String> = emptyList(),
)

data class EhViewerImportedComic(
    val comic: LocalComic,
    val label: String? = null,
)

internal data class EhViewerDownload(
    val directory: String,
    val title: String,
    val category: Int,
    val label: String? = null,
    val createdAt: Long = 0,
)

internal expect fun readEhViewerDownloads(database: Path): List<EhViewerDownload>

internal expect fun createPdfDocument(
    fileSystem: FileSystem,
    pages: List<Path>,
    title: String,
): ByteArray
