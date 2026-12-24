package com.lings.venera.data

import io.ktor.http.decodeURLPart
import kotlinx.serialization.Serializable
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * A remote sync snapshot as listed by PROPFIND.
 *
 * Four name formats exist on servers:
 * - `<epochMs>-r<revision>-<deviceTag>.json`: current format, a manifest of chunks (see
 *   DataSyncChunks.kt). Older builds only look at `.venera` names and ignore it.
 * - `<epochMs>-r<revision>-<deviceTag>.venera`: a whole snapshot. The device tag only uses letters,
 *   so the character before `.venera` is never a digit and the regex of older builds
 *   (`(?:\d+|\d+-\d+)\.venera`) does not match it at all: older builds simply ignore these files
 *   (they neither download nor prune them). The name starts with the epoch so that, like the
 *   earlier `<epochMs>.venera` files, it sorts below the Flutter app's `<day>-<version>` names
 *   (the Flutter app picks the greatest name), and its second segment is not an integer.
 * - `<epochMs>.venera`: written by earlier Compose builds, ordered by the uploader's clock.
 * - `<day>-<dataVersion>.venera`: written by the Flutter app.
 *
 * Revisioned files always rank above the two older formats.
 */
internal data class RemoteSyncFile(
    val name: String,
    val timestamp: Long,
    val legacyVersion: Long? = null,
    val revision: Long? = null,
    val deviceTag: String? = null,
    val etag: String? = null,
) {
    val isManifest: Boolean get() = name.endsWith(MANIFEST_EXTENSION, ignoreCase = true)
}

private const val MANIFEST_EXTENSION = ".json"

internal object SyncFileNames {
    private val REVISIONED =
        Regex("(\\d{1,18})-r(\\d{1,18})-([a-z]{1,32})\\.(?:venera|json)", RegexOption.IGNORE_CASE)
    private val TIMESTAMP = Regex("\\d{1,19}\\.venera", RegexOption.IGNORE_CASE)
    private val LEGACY = Regex("(\\d{1,19})-(\\d{1,19})\\.venera", RegexOption.IGNORE_CASE)

    /** The manifest name of a new revision. */
    fun format(
        revision: Long,
        epochMillis: Long,
        deviceTag: String,
    ): String {
        require(revision > 0) { "Sync revisions start at 1" }
        require(epochMillis >= 0) { "Invalid sync timestamp" }
        require(deviceTag.isNotEmpty() && deviceTag.all { it in 'a'..'z' }) { "Invalid sync device tag" }
        return "$epochMillis-r$revision-$deviceTag$MANIFEST_EXTENSION"
    }

    fun parse(
        name: String,
        etag: String? = null,
    ): RemoteSyncFile? {
        REVISIONED.matchEntire(name)?.let { match ->
            val timestamp = match.groupValues[1].toLongOrNull() ?: return null
            val revision = match.groupValues[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
            return RemoteSyncFile(
                name = name,
                timestamp = timestamp,
                revision = revision,
                deviceTag = match.groupValues[3].lowercase(),
                etag = etag,
            )
        }
        if (TIMESTAMP.matches(name)) {
            val timestamp = name.substringBeforeLast('.').toLongOrNull() ?: return null
            return RemoteSyncFile(name, timestamp, etag = etag)
        }
        LEGACY.matchEntire(name)?.let { match ->
            val day = match.groupValues[1].toLongOrNull() ?: return null
            val version = match.groupValues[2].toLongOrNull() ?: return null
            if (day > Long.MAX_VALUE / MILLIS_PER_DAY) return null
            return RemoteSyncFile(name, day * MILLIS_PER_DAY, legacyVersion = version, etag = etag)
        }
        return null
    }

    /** Stable, letters-only tag derived from the local device id (a–p per hex digit). */
    fun deviceTag(deviceId: String): String {
        val hex = deviceId.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }.take(DEVICE_TAG_LENGTH)
        if (hex.isEmpty()) return "x"
        return hex.map { digit -> 'a' + digit.digitToInt(16) }.joinToString("")
    }

    private const val DEVICE_TAG_LENGTH = 8
}

internal val REMOTE_FILE_COMPARATOR: Comparator<RemoteSyncFile> =
    compareBy<RemoteSyncFile> { file -> if (file.revision != null) 1 else 0 }
        .thenBy { file -> file.revision ?: 0L }
        .thenBy(RemoteSyncFile::timestamp)
        .thenBy { file -> file.legacyVersion ?: Long.MAX_VALUE }
        .thenBy(RemoteSyncFile::name)

/** The next upload must outrank both what this device knows and anything on the server. */
internal fun nextSyncRevision(
    knownRevision: Long,
    remoteFiles: Collection<RemoteSyncFile>,
): Long = maxOf(knownRevision, remoteFiles.maxOfOrNull { file -> file.revision ?: 0L } ?: 0L) + 1

/**
 * What this device last uploaded or applied on [server]. Stored in implicit data, so it never
 * syncs to other devices.
 */
@Serializable
internal data class SyncRevisionState(
    val server: String = "",
    val revision: Long = 0,
    val fileName: String? = null,
    val etag: String? = null,
) {
    fun isSameFile(file: RemoteSyncFile): Boolean =
        fileName == file.name &&
            (etag == null || file.etag == null || etag.normalizedEtag() == file.etag.normalizedEtag())

    fun recording(file: RemoteSyncFile): SyncRevisionState =
        copy(
            revision = maxOf(revision, file.revision ?: 0L),
            fileName = file.name,
            etag = file.etag,
        )
}

/**
 * Whether [remote] (the newest remote file) holds data this device has not applied yet. Clocks
 * of different devices are never compared for revisioned files.
 */
internal fun shouldDownloadRemote(
    remote: RemoteSyncFile,
    state: SyncRevisionState,
    legacyDataVersion: Long,
    lastSyncTime: Long,
): Boolean {
    if (state.isSameFile(remote)) return false
    val remoteRevision = remote.revision
    // An equal revision under another name is a concurrent upload that won the tie-break.
    if (remoteRevision != null) return remoteRevision >= state.revision
    // This device already uploaded or applied a revisioned snapshot here; old formats are older.
    if (state.revision > 0) return false
    remote.legacyVersion?.let { version -> return version > legacyDataVersion }
    // One-time bridge for files of earlier builds, which recorded the file-name time they synced.
    return remote.timestamp > lastSyncTime
}

/** Auto-upload must not overwrite a newer revision it has not applied yet. */
internal fun mustDownloadBeforeAutoUpload(
    remote: RemoteSyncFile?,
    state: SyncRevisionState,
): Boolean = remote?.revision != null && shouldDownloadRemote(remote, state, Long.MAX_VALUE, Long.MAX_VALUE)

/** Parses a Depth 1 PROPFIND multistatus body into sync files, one per `<response>`. */
internal fun parsePropfindSyncFiles(xml: String): List<RemoteSyncFile> {
    val responses = RESPONSE_PATTERN.findAll(xml).toList()
    val files =
        if (responses.isEmpty()) {
            // Not a recognizable multistatus document; keep the tolerant name scan.
            FALLBACK_NAME_PATTERN.findAll(xml).mapNotNull { match -> SyncFileNames.parse(match.value) }.toList()
        } else {
            responses.mapNotNull { response ->
                val body = response.groupValues[1]
                val href =
                    HREF_PATTERN
                        .find(body)
                        ?.groupValues
                        ?.get(1)
                        ?.decodeXmlText() ?: return@mapNotNull null
                val name = href.fileNameFromHref() ?: return@mapNotNull null
                val etag =
                    ETAG_PATTERN
                        .find(body)
                        ?.groupValues
                        ?.get(1)
                        ?.decodeXmlText()
                        ?.trim()
                        ?.takeIf(String::isNotEmpty)
                SyncFileNames.parse(name, etag)
            }
        }
    return files.distinctBy(RemoteSyncFile::name)
}

/** A stored chunk; [lastModified] is the server's epoch millis, when it reports one. */
internal data class RemoteSyncChunk(
    val hash: String,
    val lastModified: Long?,
)

/** Parses a Depth 1 PROPFIND multistatus body of the chunk directory. */
internal fun parsePropfindSyncChunks(xml: String): List<RemoteSyncChunk> =
    RESPONSE_PATTERN
        .findAll(xml)
        .mapNotNull { response ->
            val body = response.groupValues[1]
            val name =
                HREF_PATTERN
                    .find(body)
                    ?.groupValues
                    ?.get(1)
                    ?.decodeXmlText()
                    ?.fileNameFromHref() ?: return@mapNotNull null
            val hash = SyncChunks.hashOfFileName(name) ?: return@mapNotNull null
            val lastModified =
                LAST_MODIFIED_PATTERN
                    .find(body)
                    ?.groupValues
                    ?.get(1)
                    ?.decodeXmlText()
                    ?.trim()
                    ?.let { value ->
                        // RFC 1123 parsing also accepts the one-digit days some servers send.
                        runCatching {
                            ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
                        }.getOrNull()
                    }
            RemoteSyncChunk(hash, lastModified)
        }.distinctBy(RemoteSyncChunk::hash)
        .toList()

// PUT responses and PROPFIND listings may differ in weak markers and quoting.
private fun String.normalizedEtag(): String = trim().removePrefix("W/").trim('"')

private fun String.fileNameFromHref(): String? {
    val path = substringBefore('?').substringBefore('#').trimEnd('/')
    val segment = path.substringAfterLast('/')
    if (segment.isEmpty()) return null
    return runCatching { segment.decodeURLPart() }.getOrNull()
}

private fun String.decodeXmlText(): String =
    XML_ENTITY.replace(this) { match ->
        val entity = match.groupValues[1]
        when {
            entity == "amp" -> {
                "&"
            }

            entity == "lt" -> {
                "<"
            }

            entity == "gt" -> {
                ">"
            }

            entity == "quot" -> {
                "\""
            }

            entity == "apos" -> {
                "'"
            }

            entity.startsWith("#x", ignoreCase = true) -> {
                entity.drop(2).toIntOrNull(16)?.let(::codePointString) ?: match.value
            }

            entity.startsWith("#") -> {
                entity.drop(1).toIntOrNull()?.let(::codePointString) ?: match.value
            }

            else -> {
                match.value
            }
        }
    }

private fun codePointString(codePoint: Int): String? =
    runCatching { StringBuilder().appendCodePoint(codePoint).toString() }.getOrNull()

private const val XML_PREFIX = "(?:[A-Za-z_][\\w.-]*:)?"
private val RESPONSE_PATTERN =
    Regex("<${XML_PREFIX}response(?:\\s[^>]*)?>([\\s\\S]*?)</${XML_PREFIX}response\\s*>", RegexOption.IGNORE_CASE)
private val HREF_PATTERN =
    Regex("<${XML_PREFIX}href(?:\\s[^>]*)?>([^<]*)</${XML_PREFIX}href\\s*>", RegexOption.IGNORE_CASE)
private val ETAG_PATTERN =
    Regex("<${XML_PREFIX}getetag(?:\\s[^>]*)?>([^<]*)</${XML_PREFIX}getetag\\s*>", RegexOption.IGNORE_CASE)
private val LAST_MODIFIED_PATTERN =
    Regex(
        "<${XML_PREFIX}getlastmodified(?:\\s[^>]*)?>([^<]*)</${XML_PREFIX}getlastmodified\\s*>",
        RegexOption.IGNORE_CASE,
    )
private val FALLBACK_NAME_PATTERN =
    Regex("\\d+-r\\d+-[a-z]+\\.(?:venera|json)|(?:\\d+-\\d+|\\d+)\\.venera", RegexOption.IGNORE_CASE)
private val XML_ENTITY = Regex("&(#[xX]?[0-9A-Fa-f]+|[A-Za-z]+);")

internal const val MILLIS_PER_DAY = 86_400_000L
