package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.model.LocalComic
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.PickedFile
import com.lings.venera.settings.SettingsStore
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLPathPart
import io.ktor.util.date.GMTDateParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import okio.FileSystem
import kotlin.io.encoding.Base64
import kotlin.time.Clock

data class ComicArchiveFile(
    val name: String,
    val size: Long = 0,
    val modifiedAt: Long = 0,
)

data class ArchiveBatchResult(
    val succeeded: Int,
    val skipped: Int,
    val failed: Int,
    val errors: List<String> = emptyList(),
)

enum class ComicArchivePhase {
    Idle,
    Listing,
    Uploading,
    Restoring,
    Deleting,
}

data class ComicArchiveStatus(
    val phase: ComicArchivePhase = ComicArchivePhase.Idle,
    val current: Int = 0,
    val total: Int = 0,
    val currentTitle: String = "",
)

class ComicArchiveService(
    private val fileSystem: FileSystem,
    private val paths: AppPaths,
    private val settingsStore: SettingsStore,
    private val networkClient: NetworkClient,
    private val archiveService: ArchiveService,
) {
    private val mutex = Mutex()
    private val mutableStatus = MutableStateFlow(ComicArchiveStatus())

    val status: StateFlow<ComicArchiveStatus> = mutableStatus.asStateFlow()

    suspend fun testConnection(): AppResult<Unit> =
        operation(ComicArchivePhase.Listing) {
            val config = requireConfig()
            ensureDirectory(config)
            val response = propfind(config, depth = 0)
            require(response.status in setOf(200, 207)) {
                "WebDAV archive connection failed (HTTP ${response.status})"
            }
        }

    suspend fun list(): AppResult<List<ComicArchiveFile>> =
        operation(ComicArchivePhase.Listing) {
            val config = requireConfig()
            ensureDirectory(config)
            val response = propfind(config, depth = 1)
            require(response.status in setOf(200, 207)) {
                "WebDAV archive listing failed (HTTP ${response.status})"
            }
            parseArchiveFiles(response.body.decodeToString()).sortedByDescending(ComicArchiveFile::modifiedAt)
        }

    suspend fun backup(comics: List<LocalComic>): AppResult<ArchiveBatchResult> =
        operation(ComicArchivePhase.Uploading) {
            val config = requireConfig()
            ensureDirectory(config)
            val existing =
                runCatching {
                    val response = propfind(config, depth = 1)
                    if (response.status !in setOf(200, 207)) {
                        emptySet()
                    } else {
                        parseArchiveFiles(
                            response.body.decodeToString(),
                        ).map(ComicArchiveFile::name).toSet()
                    }
                }.onFailure { error ->
                    AppLogger.warning("ComicArchive", "Could not prefetch the remote archive list", error)
                }.getOrDefault(emptySet())
            var succeeded = 0
            var skipped = 0
            val errors = mutableListOf<String>()
            comics.forEachIndexed { index, comic ->
                mutableStatus.value =
                    ComicArchiveStatus(ComicArchivePhase.Uploading, index + 1, comics.size, comic.title)
                val fileName = backupFileName(comic)
                if (fileName in existing) {
                    skipped += 1
                    return@forEachIndexed
                }
                runCatching {
                    val bytes =
                        when (val exported = archiveService.exportCbz(comic)) {
                            is AppResult.Success -> {
                                exported.value
                            }

                            is AppResult.Failure -> {
                                throw exported.throwable ?: IllegalStateException(exported.message)
                            }
                        }
                    val response =
                        networkClient.request(
                            NetworkRequest(
                                url = config.fileUrl(fileName),
                                method = "PUT",
                                headers = config.headers() + ("Content-Type" to "application/vnd.comicbook+zip"),
                                body = bytes,
                                timeoutMillis = WEB_DAV_TIMEOUT,
                                isWebDav = true,
                            ),
                        )
                    require(response.status in 200..299) {
                        "Upload failed (HTTP ${response.status})"
                    }
                }.onSuccess {
                    succeeded += 1
                }.onFailure { error ->
                    errors += "${comic.title}: ${error.message ?: error::class.simpleName}"
                }
            }
            ArchiveBatchResult(succeeded, skipped, errors.size, errors)
        }

    suspend fun restore(files: List<ComicArchiveFile>): AppResult<ArchiveBatchResult> =
        operation(ComicArchivePhase.Restoring) {
            val config = requireConfig()
            var succeeded = 0
            val errors = mutableListOf<String>()
            files.forEachIndexed { index, file ->
                mutableStatus.value =
                    ComicArchiveStatus(ComicArchivePhase.Restoring, index + 1, files.size, file.name)
                val temporary =
                    paths.cacheDirectory / ".comic-restore-${Clock.System.now().toEpochMilliseconds()}-$index.cbz"
                runCatching {
                    val response =
                        networkClient.request(
                            NetworkRequest(
                                url = config.fileUrl(file.name),
                                headers = config.headers(),
                                timeoutMillis = WEB_DAV_TIMEOUT,
                                isWebDav = true,
                            ),
                        )
                    require(response.status in 200..299) {
                        "Download failed (HTTP ${response.status})"
                    }
                    fileSystem.createDirectories(paths.cacheDirectory)
                    fileSystem.write(temporary) { write(response.body) }
                    when (
                        val imported =
                            archiveService.importComics(
                                listOf(PickedFile(file.name, temporary, "application/vnd.comicbook+zip")),
                            )
                    ) {
                        is AppResult.Success -> {
                            require(imported.value.isNotEmpty()) { "No comic was imported" }
                        }

                        is AppResult.Failure -> {
                            throw imported.throwable ?: IllegalStateException(imported.message)
                        }
                    }
                }.onSuccess {
                    succeeded += 1
                }.onFailure { error ->
                    errors += "${file.name}: ${error.message ?: error::class.simpleName}"
                }
                runCatching { fileSystem.delete(temporary) }.onFailure { throwable ->
                    AppLogger.warning("ComicArchive", "Could not delete temporary archive", throwable)
                }
            }
            ArchiveBatchResult(succeeded, 0, errors.size, errors)
        }

    suspend fun delete(files: List<ComicArchiveFile>): AppResult<ArchiveBatchResult> =
        operation(ComicArchivePhase.Deleting) {
            val config = requireConfig()
            var succeeded = 0
            val errors = mutableListOf<String>()
            files.forEachIndexed { index, file ->
                mutableStatus.value =
                    ComicArchiveStatus(ComicArchivePhase.Deleting, index + 1, files.size, file.name)
                runCatching {
                    val response =
                        networkClient.request(
                            NetworkRequest(
                                url = config.fileUrl(file.name),
                                method = "DELETE",
                                headers = config.headers(),
                                timeoutMillis = WEB_DAV_TIMEOUT,
                                isWebDav = true,
                            ),
                        )
                    require(response.status in 200..299 || response.status == 404) {
                        "Delete failed (HTTP ${response.status})"
                    }
                }.onSuccess {
                    succeeded += 1
                }.onFailure { error ->
                    errors += "${file.name}: ${error.message ?: error::class.simpleName}"
                }
            }
            ArchiveBatchResult(succeeded, 0, errors.size, errors)
        }

    private suspend fun ensureDirectory(config: ArchiveConfig) {
        var current = config.serverUrl.trimEnd('/')
        config.remoteDirectory
            .trim('/')
            .split('/')
            .filter(String::isNotBlank)
            .forEach { segment ->
                current += "/${segment.encodeURLPathPart()}"
                val response =
                    networkClient.request(
                        NetworkRequest(
                            url = current,
                            method = "MKCOL",
                            headers = config.headers(),
                            timeoutMillis = WEB_DAV_TIMEOUT,
                            isWebDav = true,
                        ),
                    )
                require(response.status in 200..299 || response.status == 405) {
                    "Could not create WebDAV archive directory (HTTP ${response.status})"
                }
            }
    }

    private suspend fun propfind(
        config: ArchiveConfig,
        depth: Int,
    ) = networkClient.request(
        NetworkRequest(
            url = config.directoryUrl(),
            method = "PROPFIND",
            headers = config.headers() + ("Depth" to depth.toString()),
            textBody = PROPFIND_BODY,
            timeoutMillis = WEB_DAV_TIMEOUT,
            isWebDav = true,
        ),
    )

    private fun requireConfig(): ArchiveConfig {
        val settings = settingsStore.settings.value
        val values = settings.backupWebdav
        val server = values.getOrNull(0)?.trim().orEmpty()
        require(server.isNotBlank()) { "WebDAV archive is not configured" }
        require(server.startsWith("http://") || server.startsWith("https://")) {
            "Invalid WebDAV archive address"
        }
        return ArchiveConfig(
            serverUrl = server,
            username = values.getOrNull(1).orEmpty(),
            password = values.getOrNull(2).orEmpty(),
            remoteDirectory = settings.backupWebdavPath.ifBlank { "/venera_backup/" },
        )
    }

    private suspend fun <T> operation(
        phase: ComicArchivePhase,
        block: suspend () -> T,
    ): AppResult<T> =
        mutex.withLock {
            mutableStatus.value = ComicArchiveStatus(phase)
            runCatching { block() }.fold(
                onSuccess = { value ->
                    mutableStatus.value = ComicArchiveStatus()
                    AppResult.Success(value)
                },
                onFailure = { error ->
                    mutableStatus.value = ComicArchiveStatus()
                    AppLogger.error("ComicArchive", "$phase failed", error)
                    AppResult.Failure(error.message ?: "Comic archive operation failed", error)
                },
            )
        }

    private fun backupFileName(comic: LocalComic): String {
        val date =
            Clock.System
                .now()
                .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
                .date
        val title =
            comic.title
                .replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), "_")
                .trim()
                .take(96)
                .ifBlank { "comic" }
        return "${title}_$date.cbz"
    }

    private fun parseArchiveFiles(xml: String): List<ComicArchiveFile> =
        DAV_RESPONSE
            .findAll(xml)
            .mapNotNull { response ->
                val block = response.value
                val href =
                    DAV_HREF
                        .find(block)
                        ?.groupValues
                        ?.get(1)
                        ?.xmlUnescape() ?: return@mapNotNull null
                val name = href.trimEnd('/').substringAfterLast('/').decodeURLPart()
                if (!name.endsWith(".cbz", ignoreCase = true)) return@mapNotNull null
                val size =
                    DAV_SIZE
                        .find(block)
                        ?.groupValues
                        ?.get(1)
                        ?.trim()
                        ?.toLongOrNull() ?: 0L
                val modified =
                    DAV_MODIFIED
                        .find(block)
                        ?.groupValues
                        ?.get(1)
                        ?.trim()
                        ?.let { value -> runCatching { HTTP_DATE_PARSER.parse(value).timestamp }.getOrNull() } ?: 0L
                ComicArchiveFile(name, size, modified)
            }.distinctBy(ComicArchiveFile::name)
            .toList()

    private data class ArchiveConfig(
        val serverUrl: String,
        val username: String,
        val password: String,
        val remoteDirectory: String,
    ) {
        fun headers(): Map<String, String> {
            if (username.isBlank() && password.isBlank()) return emptyMap()
            val token = Base64.encode("$username:$password".encodeToByteArray())
            return mapOf("Authorization" to "Basic $token")
        }

        fun directoryUrl(): String =
            buildString {
                append(serverUrl.trimEnd('/'))
                remoteDirectory
                    .trim('/')
                    .split('/')
                    .filter(String::isNotBlank)
                    .forEach { segment -> append('/').append(segment.encodeURLPathPart()) }
                append('/')
            }

        fun fileUrl(name: String): String = directoryUrl() + name.encodeURLPathPart()
    }

    private companion object {
        const val WEB_DAV_TIMEOUT = 180_000L
        const val PROPFIND_BODY =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getlastmodified/><d:getcontentlength/><d:resourcetype/></d:prop></d:propfind>"""
        val DAV_RESPONSE =
            Regex(
                "<(?:[A-Za-z0-9_-]+:)?response\\b[^>]*>.*?</(?:[A-Za-z0-9_-]+:)?response>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
            )
        val DAV_HREF =
            Regex(
                "<(?:[A-Za-z0-9_-]+:)?href\\b[^>]*>(.*?)</(?:[A-Za-z0-9_-]+:)?href>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
            )
        val DAV_SIZE =
            Regex(
                "<(?:[A-Za-z0-9_-]+:)?getcontentlength\\b[^>]*>(.*?)</(?:[A-Za-z0-9_-]+:)?getcontentlength>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
            )
        val DAV_MODIFIED =
            Regex(
                "<(?:[A-Za-z0-9_-]+:)?getlastmodified\\b[^>]*>(.*?)</(?:[A-Za-z0-9_-]+:)?getlastmodified>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
            )
        val HTTP_DATE_PARSER = GMTDateParser("***, dd MMM YYYY hh:mm:ss zzz")
    }
}

private fun String.xmlUnescape(): String =
    replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
