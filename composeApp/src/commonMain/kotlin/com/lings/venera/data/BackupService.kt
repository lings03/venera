package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.platform.PickedFile
import okio.Path

data class WebDavBackupConfig(
    val serverUrl: String,
    val username: String,
    val password: String,
    val remoteDirectory: String,
)

data class PicaImportResult(
    val favorites: Int,
    val histories: Int,
    val imageFavorites: Int,
)

interface BackupService {
    suspend fun exportBackup(): AppResult<ByteArray>

    suspend fun stageRestore(file: PickedFile): AppResult<Unit>

    suspend fun stageRestore(bytes: ByteArray): AppResult<Unit>

    suspend fun importPicaData(file: PickedFile): AppResult<PicaImportResult>

    suspend fun uploadToWebDav(config: WebDavBackupConfig): AppResult<Unit>

    suspend fun downloadFromWebDav(config: WebDavBackupConfig): AppResult<Unit>
}

internal data class PicaFavoriteFolder(
    val name: String,
    val sourceKey: String? = null,
    val sourceFolder: String? = null,
)

internal data class PicaFavoriteRow(
    val folder: String,
    val comicId: String,
    val title: String,
    val cover: String,
    val author: String?,
    val type: Int,
    val tags: List<String>,
)

internal data class PicaHistoryRow(
    val comicId: String,
    val title: String,
    val subtitle: String?,
    val cover: String,
    val type: Int,
    val chapter: Int,
    val page: Int,
    val maxPage: Int?,
    val time: Long,
)

internal data class PicaImageFavoriteRow(
    val encodedComicId: String,
    val title: String,
    val chapter: Int,
    val page: Int,
)

internal data class PicaData(
    val folders: List<PicaFavoriteFolder>,
    val favorites: List<PicaFavoriteRow>,
    val histories: List<PicaHistoryRow>,
    val imageFavorites: List<PicaImageFavoriteRow>,
)

internal expect fun readPicaData(
    favoritesDatabase: Path?,
    historyDatabase: Path?,
): PicaData
