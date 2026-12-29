package com.lings.venera.data

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.LocalComic
import com.lings.venera.platform.PickedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import okio.FileSystem
import okio.Path
import okio.utf8Size
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.time.Clock

fun createArchiveService(
    fileSystem: FileSystem,
    localLibrary: LocalLibrary,
    localComicsRepository: LocalComicsRepository,
    sourceKeys: () -> Collection<String> = { emptyList() },
): ArchiveService = JvmArchiveService(fileSystem, localLibrary, localComicsRepository, sourceKeys)

private class JvmArchiveService(
    private val fileSystem: FileSystem,
    private val localLibrary: LocalLibrary,
    private val localComicsRepository: LocalComicsRepository,
    private val sourceKeys: () -> Collection<String>,
) : ArchiveService {
    override suspend fun importComics(files: List<PickedFile>): AppResult<List<LocalComic>> =
        result("import comics") {
            files.map { file -> importComic(file) }
        }

    override suspend fun importDirectories(
        directory: Path,
        multiple: Boolean,
        copyToLibrary: Boolean,
    ): AppResult<List<LocalComic>> =
        result("import comic directories") {
            require(fileSystem.exists(directory) && fileSystem.metadata(directory).isDirectory) {
                "The selected comic directory does not exist"
            }
            val candidates =
                if (multiple) {
                    fileSystem
                        .list(directory)
                        .filter { child -> fileSystem.metadata(child).isDirectory }
                        .sortedBy { child -> child.name.lowercase() }
                } else {
                    listOf(directory)
                }
            candidates.mapNotNull { candidate ->
                runCatching { importDirectory(candidate, copyToLibrary) }
                    .onFailure { throwable ->
                        AppLogger.warning("Archive", "Could not import ${candidate.name}", throwable)
                    }.getOrNull()
            }
        }

    override suspend fun importEhViewer(
        database: PickedFile,
        downloadsDirectory: Path,
        copyToLibrary: Boolean,
    ): AppResult<List<EhViewerImportedComic>> =
        result("import EhViewer downloads") {
            require(fileSystem.exists(downloadsDirectory) && fileSystem.metadata(downloadsDirectory).isDirectory) {
                "The EhViewer downloads directory does not exist"
            }
            readEhViewerDownloads(database.path).mapNotNull { row ->
                runCatching {
                    val source = safeChildDirectory(downloadsDirectory, row.directory)
                    require(fileSystem.exists(source) && fileSystem.metadata(source).isDirectory) {
                        "The download directory is missing: ${row.directory}"
                    }
                    importDirectory(
                        source = source,
                        copyToLibrary = copyToLibrary,
                        title = row.title,
                        tags = listOf(ehViewerCategory(row.category)),
                        createdAt = row.createdAt,
                    )?.let { comic -> EhViewerImportedComic(comic, row.label) }
                }.onFailure { throwable ->
                    AppLogger.warning("Archive", "Could not import EhViewer download ${row.directory}", throwable)
                }.getOrNull()
            }
        }

    override suspend fun importDownloadedComic(
        file: PickedFile,
        details: ComicDetails,
    ): AppResult<LocalComic> =
        result("import downloaded comic") {
            require(localComicsRepository.get(details.comicId, details.sourceKey) == null) {
                "The comic is already in the local library"
            }
            val temporary = localLibrary.rootDirectory / ".archive-${UUID.randomUUID()}"
            val target =
                uniqueTarget(
                    sanitizePathSegment("${details.title}_${details.comicId.take(12)}"),
                )
            fileSystem.createDirectories(temporary)
            try {
                if (file.path.extension().equals("7z", ignoreCase = true) || isSevenZip(file.path)) {
                    extractSevenZip(file.path, temporary)
                } else {
                    extractZip(file.path, temporary)
                }
                val images = listImagesRecursively(singleDirectoryOrSelf(temporary))
                require(images.isNotEmpty()) { "The archive contains no supported images" }
                fileSystem.createDirectories(target)
                val explicitCover =
                    images.firstOrNull { image ->
                        image.nameWithoutExtension().equals("cover", ignoreCase = true)
                    }
                val coverSource = explicitCover ?: images.first()
                val coverName = "cover.${coverSource.extension()}"
                fileSystem.copy(coverSource, target / coverName)
                val pages = if (explicitCover != null && images.size > 1) images - explicitCover else images
                pages.forEachIndexed { index, source -> copyPage(source, target, index) }
                LocalComic(
                    comicId = details.comicId,
                    sourceKey = details.sourceKey,
                    title = details.title,
                    subtitle = details.subtitle,
                    tags = details.plainTags,
                    directory = localLibrary.storedDirectory(target),
                    chapters = JsonObject(emptyMap()),
                    cover = coverName,
                    comicType = dartStringHash(details.sourceKey),
                    downloadedChapters = emptyList(),
                    createdAt = Clock.System.now().toEpochMilliseconds(),
                ).also(localComicsRepository::put)
            } catch (throwable: Throwable) {
                if (fileSystem.exists(target)) fileSystem.deleteRecursively(target)
                throw throwable
            } finally {
                if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
            }
        }

    override suspend fun scanLocalLibrary(): AppResult<List<LocalComic>> =
        result("scan local comics") {
            fileSystem.createDirectories(localLibrary.rootDirectory)
            val knownDirectories =
                localComicsRepository
                    .allNow()
                    .map { comic ->
                        localLibrary.comicDirectory(comic).toString()
                    }.toSet()
            fileSystem
                .list(localLibrary.rootDirectory)
                .filter { directory ->
                    !directory.name.startsWith('.') &&
                        fileSystem.metadata(directory).isDirectory &&
                        directory.toString() !in knownDirectories
                }.mapNotNull { directory ->
                    runCatching { restoreLocalComic(directory) }
                        .onFailure { throwable ->
                            AppLogger.warning(
                                "Archive",
                                "Could not restore local directory ${directory.name}",
                                throwable,
                            )
                        }.getOrNull()
                }
        }

    override suspend fun exportComicMigration(comics: List<LocalComic>): AppResult<ByteArray> =
        result("export comic migration") {
            require(comics.isNotEmpty()) { "There are no comics to migrate" }
            val exportDirectories =
                comics.mapIndexed {
                    index,
                    comic,
                    ->
                    "comic-${index + 1}-${sanitizePathSegment(comic.comicId)}"
                }
            val metadata =
                buildJsonObject {
                    put("version", JsonPrimitive(1))
                    put("exportTime", JsonPrimitive(Clock.System.now().toString()))
                    put("totalCount", JsonPrimitive(comics.size))
                    put(
                        "comics",
                        buildJsonArray {
                            comics.forEachIndexed { index, comic ->
                                add(comic.migrationMetadata(exportDirectories[index]))
                            }
                        },
                    )
                }
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                zip.putText("metadata.json", metadata.toString())
                comics.forEachIndexed { index, comic ->
                    val source = localLibrary.comicDirectory(comic)
                    require(fileSystem.exists(source)) { "Comic directory is missing: ${comic.title}" }
                    addDirectoryToZip(zip, source, exportDirectories[index], comic)
                }
            }
            output.toByteArray()
        }

    override suspend fun importComicMigration(file: PickedFile): AppResult<ComicMigrationResult> =
        result("import comic migration") {
            val temporary = localLibrary.rootDirectory / ".migration-${UUID.randomUUID()}"
            fileSystem.createDirectories(temporary)
            try {
                extractZip(file.path, temporary)
                val metadataFile = temporary / "metadata.json"
                require(fileSystem.exists(metadataFile)) { "Invalid comic migration: metadata.json is missing" }
                val root =
                    AppJson.parseToJsonElement(fileSystem.read(metadataFile) { readUtf8() }) as? JsonObject
                        ?: error("Invalid comic migration metadata")
                val entries = root["comics"] as? JsonArray ?: error("Comic migration contains no comic list")
                var imported = 0
                var skipped = 0
                val errors = mutableListOf<String>()
                entries.forEach { element ->
                    val value = element as? JsonObject
                    if (value == null) {
                        errors += "Invalid comic metadata entry"
                        return@forEach
                    }
                    val title = value.string("title").ifBlank { value.string("id") }
                    runCatching {
                        val comicId = value.string("id").ifBlank { error("Comic ID is missing") }
                        val comicType = value.int("comicType") ?: 0
                        val sourceKey =
                            value.string("sourceKey").ifBlank {
                                legacySourceKey(comicType, sourceKeys())
                            }
                        if (localComicsRepository.get(comicId, sourceKey) != null) {
                            skipped += 1
                            return@runCatching
                        }
                        val sourceDirectory =
                            value
                                .string(
                                    "sourceDirectory",
                                ).ifBlank { error("Source directory is missing") }
                        val source = safeArchiveTarget(temporary, sourceDirectory)
                        require(fileSystem.exists(source) && fileSystem.metadata(source).isDirectory) {
                            "Comic directory is missing"
                        }
                        val preferredDirectory =
                            value
                                .string("directory")
                                .substringAfterLast('/')
                                .substringAfterLast('\\')
                                .ifBlank { title }
                        val target = uniqueTarget(sanitizePathSegment(preferredDirectory))
                        copyDirectory(source, target)
                        val comic =
                            LocalComic(
                                comicId = comicId,
                                sourceKey = sourceKey,
                                title = title,
                                subtitle = value.string("subtitle"),
                                tags = value.stringList("tags"),
                                directory = localLibrary.storedDirectory(target),
                                chapters = value["chapters"] as? JsonObject ?: JsonObject(emptyMap()),
                                cover = value.string("cover"),
                                comicType = comicType,
                                downloadedChapters = value.stringList("downloadedChapters"),
                                createdAt = value.long("createdAt") ?: Clock.System.now().toEpochMilliseconds(),
                            )
                        try {
                            localComicsRepository.put(comic)
                        } catch (throwable: Throwable) {
                            if (fileSystem.exists(target)) fileSystem.deleteRecursively(target)
                            throw throwable
                        }
                        imported += 1
                    }.onFailure { throwable ->
                        errors += "$title: ${throwable.message ?: throwable::class.simpleName}"
                    }
                }
                ComicMigrationResult(imported = imported, skipped = skipped, errors = errors)
            } finally {
                if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
            }
        }

    override suspend fun exportCbz(
        comic: LocalComic,
        chapterIds: Set<String>?,
    ): AppResult<ByteArray> =
        result("export CBZ") {
            val pages = comic.orderedPages(chapterIds)
            require(pages.isNotEmpty()) { "The comic directory contains no images" }
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                pages.forEachIndexed { index, page ->
                    zip.putNextEntry(ZipEntry("${(index + 1).toString().padStart(4, '0')}.${page.extension()}"))
                    fileSystem.read(page) { readAll().let(zip::write) }
                    zip.closeEntry()
                }
                val cover = localLibrary.cover(comic)
                if (fileSystem.exists(cover)) {
                    zip.putNextEntry(ZipEntry("cover.${cover.extension()}"))
                    fileSystem.read(cover) { readAll().let(zip::write) }
                    zip.closeEntry()
                }
                zip.putText("metadata.json", comic.cbzMetadata(pages, chapterIds).toString())
                zip.putText("ComicInfo.xml", comic.comicInfoXml(pages.size))
            }
            output.toByteArray()
        }

    override suspend fun exportEpub(
        comic: LocalComic,
        chapterIds: Set<String>?,
    ): AppResult<ByteArray> =
        result("export EPUB") {
            val pages = comic.orderedPages(chapterIds)
            require(pages.isNotEmpty()) { "The comic directory contains no images" }
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                val mimetype = ZipEntry("mimetype").apply { method = ZipEntry.STORED }
                val mimetypeBytes = "application/epub+zip".encodeToByteArray()
                mimetype.size = mimetypeBytes.size.toLong()
                mimetype.compressedSize = mimetypeBytes.size.toLong()
                mimetype.crc =
                    java.util.zip
                        .CRC32()
                        .apply { update(mimetypeBytes) }
                        .value
                zip.putNextEntry(mimetype)
                zip.write(mimetypeBytes)
                zip.closeEntry()
                zip.putText(
                    "META-INF/container.xml",
                    """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""",
                )
                val manifest = StringBuilder()
                val spine = StringBuilder()
                pages.forEachIndexed { index, page ->
                    val imageName = "images/${(index + 1).toString().padStart(4, '0')}.${page.extension()}"
                    val pageName = "pages/${(index + 1).toString().padStart(4, '0')}.xhtml"
                    zip.putNextEntry(ZipEntry("OEBPS/$imageName"))
                    fileSystem.read(page) { readAll().let(zip::write) }
                    zip.closeEntry()
                    zip.putText(
                        "OEBPS/$pageName",
                        """<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>${comic.title.xml()}</title><style>html,body{margin:0;padding:0;text-align:center}img{max-width:100%;max-height:100vh}</style></head><body><img src="../$imageName" alt="${index + 1}"/></body></html>""",
                    )
                    manifest.append("<item id=\"p$index\" href=\"$pageName\" media-type=\"application/xhtml+xml\"/>")
                    manifest.append(
                        "<item id=\"i$index\" href=\"$imageName\" media-type=\"${page.mediaType()}\"/>",
                    )
                    spine.append("<itemref idref=\"p$index\"/>")
                }
                zip.putText(
                    "OEBPS/content.opf",
                    """<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="book-id">urn:uuid:${UUID.randomUUID()}</dc:identifier><dc:title>${comic.title.xml()}</dc:title><dc:creator>${comic.subtitle.xml()}</dc:creator><dc:language>und</dc:language></metadata><manifest>$manifest</manifest><spine>$spine</spine></package>""",
                )
            }
            output.toByteArray()
        }

    override suspend fun exportPdf(
        comic: LocalComic,
        chapterIds: Set<String>?,
    ): AppResult<ByteArray> =
        result("export PDF") {
            val pages = comic.orderedPages(chapterIds)
            require(pages.isNotEmpty()) { "The comic directory contains no images" }
            createPdfDocument(fileSystem, pages, comic.title)
        }

    private fun importComic(pickedFile: PickedFile): LocalComic {
        val temporary = localLibrary.rootDirectory / ".import-${UUID.randomUUID()}"
        fileSystem.createDirectories(temporary)
        try {
            if (pickedFile.path.extension().equals("7z", ignoreCase = true) || isSevenZip(pickedFile.path)) {
                extractSevenZip(pickedFile.path, temporary)
            } else {
                extractZip(pickedFile.path, temporary)
            }
            return createLocalComic(pickedFile, temporary)
        } finally {
            if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
        }
    }

    private fun importDirectory(
        source: Path,
        copyToLibrary: Boolean,
        title: String? = null,
        tags: List<String> = emptyList(),
        createdAt: Long = 0,
    ): LocalComic? {
        val duplicate =
            localComicsRepository.allNow().any { comic ->
                localLibrary.comicDirectory(comic).normalized() == source.normalized() ||
                    (title != null && comic.title == title)
            }
        if (duplicate) return null
        val alreadyManaged = source.isInside(localLibrary.rootDirectory)
        if (!copyToLibrary || alreadyManaged) {
            return restoreLocalComic(
                directory = source,
                titleOverride = title,
                tags = tags,
                createdAt = createdAt,
                copyCover = alreadyManaged,
            )
        }
        val target = uniqueTarget(sanitizePathSegment(title ?: source.name))
        try {
            copyDirectory(source, target)
            return restoreLocalComic(target, title, tags, createdAt)
                ?: run {
                    fileSystem.deleteRecursively(target)
                    null
                }
        } catch (throwable: Throwable) {
            if (fileSystem.exists(target)) fileSystem.deleteRecursively(target)
            throw throwable
        }
    }

    private fun restoreLocalComic(
        directory: Path,
        titleOverride: String? = null,
        tags: List<String> = emptyList(),
        createdAt: Long = 0,
        copyCover: Boolean = true,
    ): LocalComic? {
        val chapterCovers = linkedMapOf<String, Path>()
        var cover: Path? = null
        var firstImage: Path? = null
        for (child in fileSystem.list(directory).sortedBy { it.name.lowercase() }) {
            if (child.isFinderMetadata()) continue
            val metadata = fileSystem.metadata(child)
            if (metadata.isDirectory) {
                firstChapterImage(child)?.let { page -> chapterCovers[child.name] = page }
            } else if (metadata.isRegularFile && child.isChapterImage()) {
                if (firstImage == null) firstImage = child
                if (cover == null && child.nameWithoutExtension().equals("cover", ignoreCase = true)) cover = child
            }
        }
        val chapters = orderedChapterNames(directory, chapterCovers.keys)
        val firstPage = cover ?: firstImage ?: chapters.keys.firstOrNull()?.let(chapterCovers::get) ?: return null
        val generated = directory / "cover.${firstPage.extension()}"
        val coverName =
            if (copyCover && cover == null && !fileSystem.exists(generated)) {
                fileSystem.copy(firstPage, generated)
                generated.name
            } else {
                firstPage.relativeTo(directory).toString()
            }
        val rawName = directory.name
        val suffix = rawName.substringAfterLast('_', "")
        val title =
            titleOverride
                ?.takeIf(String::isNotBlank)
                ?: if (
                    suffix.length in 6..16 &&
                    suffix.all { character -> character.isLetterOrDigit() || character == '-' }
                ) {
                    rawName.substringBeforeLast('_')
                } else {
                    rawName
                }
        val comic =
            LocalComic(
                comicId = UUID.randomUUID().toString(),
                sourceKey = "local",
                title = title,
                subtitle = "",
                tags = tags,
                directory = localLibrary.storedDirectory(directory),
                chapters = JsonObject(chapters.mapValues { JsonPrimitive(it.value) }),
                cover = coverName,
                comicType = 0,
                downloadedChapters = chapters.keys.toList(),
                createdAt =
                    createdAt.takeIf { it > 0 }
                        ?: fileSystem.metadata(directory).createdAtMillis
                        ?: Clock.System.now().toEpochMilliseconds(),
            )
        localComicsRepository.put(comic)
        return comic
    }

    private fun createLocalComic(
        pickedFile: PickedFile,
        extracted: Path,
    ): LocalComic {
        val contentRoot = singleDirectoryOrSelf(extracted)
        val metadata = readMetadata(contentRoot) ?: readComicInfo(contentRoot)
        val title = metadata?.title ?: pickedFile.name.substringBeforeLast('.')
        val target = uniqueTarget(sanitizePathSegment(title))
        fileSystem.createDirectories(target)
        val allImages = listImagesRecursively(contentRoot)
        require(allImages.isNotEmpty()) { "The archive contains no supported images" }
        val explicitCover =
            allImages.firstOrNull { it.parent == contentRoot && it.nameWithoutExtension().equals("cover", true) }
        var cover = explicitCover ?: allImages.first()

        val chapters = linkedMapOf<String, String>()
        val downloaded = mutableListOf<String>()
        val metadataChapters = metadata?.chapters.orEmpty()
        if (metadataChapters.isNotEmpty()) {
            metadataChapters.forEachIndexed { chapterIndex, chapter ->
                val chapterId = chapterIndex.toString()
                val directory = target / chapterId
                fileSystem.createDirectories(directory)
                val selected =
                    allImages.subList(
                        (chapter.start - 1).coerceAtLeast(0),
                        chapter.end.coerceAtMost(allImages.size),
                    )
                selected.forEachIndexed { pageIndex, source -> copyPage(source, directory, pageIndex) }
                chapters[chapterId] = chapter.title
                downloaded += chapterId
            }
        } else {
            val byDirectory =
                allImages
                    .filterNot {
                        it == explicitCover
                    }.groupBy { page ->
                        val parent = page.parent
                        if (parent == null || parent == contentRoot) "" else parent.relativeTo(contentRoot).toString()
                    }
            if (byDirectory.keys.any(String::isNotBlank)) {
                val ordered = orderedChapterNames(contentRoot, byDirectory.keys)
                if (explicitCover == null) cover = byDirectory.getValue(ordered.keys.first()).first()
                ordered.entries.forEachIndexed { chapterIndex, (name, chapterTitle) ->
                    val chapterId = chapterIndex.toString()
                    val directory = target / chapterId
                    fileSystem.createDirectories(directory)
                    val images = byDirectory.getValue(name)
                    images.forEachIndexed { pageIndex, source -> copyPage(source, directory, pageIndex) }
                    chapters[chapterId] = chapterTitle.ifBlank { "Chapter ${chapterIndex + 1}" }
                    downloaded += chapterId
                }
            } else {
                allImages.filterNot { it == explicitCover }.forEachIndexed { pageIndex, source ->
                    copyPage(source, target, pageIndex)
                }
            }
        }
        val coverName = "cover.${cover.extension()}"
        fileSystem.copy(cover, target / coverName)
        val comic =
            LocalComic(
                comicId = UUID.randomUUID().toString(),
                sourceKey = "local",
                title = title,
                subtitle = metadata?.author.orEmpty(),
                tags = metadata?.tags.orEmpty(),
                directory = localLibrary.storedDirectory(target),
                chapters = JsonObject(chapters.mapValues { JsonPrimitive(it.value) }),
                cover = coverName,
                comicType = 0,
                downloadedChapters = downloaded,
                createdAt = Clock.System.now().toEpochMilliseconds(),
            )
        localComicsRepository.put(comic)
        return comic
    }

    private fun extractZip(
        archive: Path,
        target: Path,
    ) {
        var entryCount = 0
        var totalBytes = 0L
        fileSystem.read(archive) {
            ZipInputStream(inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    require(entryCount <= MAX_ARCHIVE_ENTRIES) { "The archive contains too many files" }
                    require(entry.size < 0 || entry.size <= MAX_ARCHIVE_ENTRY_BYTES) { "An archive entry is too large" }
                    val output = safeArchiveTarget(target, entry.name)
                    if (entry.isDirectory) {
                        fileSystem.createDirectories(output)
                    } else {
                        fileSystem.createDirectories(output.parent!!)
                        var copied = 0L
                        fileSystem.write(output) {
                            copied =
                                copyLimited(
                                    input = zip,
                                    output = outputStream(),
                                    limit = minOf(MAX_ARCHIVE_ENTRY_BYTES, MAX_ARCHIVE_TOTAL_BYTES - totalBytes),
                                )
                        }
                        totalBytes += copied
                        require(totalBytes <= MAX_ARCHIVE_TOTAL_BYTES) { "The extracted archive is too large" }
                    }
                    zip.closeEntry()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSevenZip(
        archive: Path,
        target: Path,
    ) {
        var entryCount = 0
        var totalBytes = 0L
        SevenZFile(File(archive.toString())).use { sevenZip ->
            while (true) {
                val entry = sevenZip.nextEntry ?: break
                entryCount += 1
                require(entryCount <= MAX_ARCHIVE_ENTRIES) { "The archive contains too many files" }
                require(entry.size <= MAX_ARCHIVE_ENTRY_BYTES) { "An archive entry is too large" }
                val output = safeArchiveTarget(target, entry.name)
                if (entry.isDirectory) {
                    fileSystem.createDirectories(output)
                } else {
                    fileSystem.createDirectories(output.parent!!)
                    sevenZip.getInputStream(entry).use { input ->
                        var copied = 0L
                        fileSystem.write(output) {
                            copied =
                                copyLimited(
                                    input = input,
                                    output = outputStream(),
                                    limit = minOf(MAX_ARCHIVE_ENTRY_BYTES, MAX_ARCHIVE_TOTAL_BYTES - totalBytes),
                                )
                        }
                        totalBytes += copied
                        require(totalBytes <= MAX_ARCHIVE_TOTAL_BYTES) { "The extracted archive is too large" }
                    }
                }
            }
        }
    }

    // Prime's index is an ordered dictionary of directory names. Only match names already
    // discovered on disk, never resolve paths from the JSON or drop chapters missing from it.
    private fun orderedChapterNames(
        root: Path,
        directories: Set<String>,
    ): Map<String, String> {
        if (directories.isEmpty()) return emptyMap()
        val index = runCatching { readChapterIndex(root) }.getOrNull()
        return buildMap(directories.size) {
            index?.forEach { (key, value) ->
                val name = key.trim()
                if (name !in directories || name.isEmpty() || '/' in name || '\\' in name) return@forEach
                if (value !is JsonPrimitive || !value.isString) return@forEach
                val title = value.content.trim()
                if (title.isNotEmpty()) put(name, title)
            }
            for (name in directories) {
                if (name !in this) put(name, name)
            }
        }
    }

    private fun readChapterIndex(root: Path): JsonObject? {
        val file = root / CHAPTER_INDEX_FILE
        val metadata = fileSystem.metadataOrNull(file) ?: return null
        if (!metadata.isRegularFile || metadata.symlinkTarget != null) return null
        if ((metadata.size ?: 0L) > MAX_CHAPTER_INDEX_BYTES) return null
        return fileSystem.read(file) {
            if (request(MAX_CHAPTER_INDEX_BYTES + 1)) return@read null
            val text = readByteArray().decodeToString(throwOnInvalidSequence = true)
            val json = Json.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject
            json?.get("chapters") as? JsonObject
        }
    }

    private fun readMetadata(root: Path): CbzMetadata? {
        val file = root / "metadata.json"
        if (!fileSystem.exists(file)) return null
        return runCatching {
            val json = AppJson.parseToJsonElement(fileSystem.read(file) { readUtf8() }) as JsonObject
            CbzMetadata(
                title = (json["title"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                author = (json["author"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                tags =
                    (json["tags"] as? JsonArray)
                        ?.mapNotNull { value ->
                            (value as? JsonPrimitive)?.contentOrNull
                        }.orEmpty(),
                chapters =
                    (json["chapters"] as? JsonArray)
                        ?.mapNotNull { value ->
                            val chapter = value as? JsonObject ?: return@mapNotNull null
                            CbzChapter(
                                title = (chapter["title"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                                start = (chapter["start"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 1,
                                end = (chapter["end"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 1,
                            )
                        }.orEmpty(),
            )
        }.onFailure { throwable ->
            AppLogger.warning("Archive", "Could not parse metadata.json", throwable)
        }.getOrNull()
    }

    private fun readComicInfo(root: Path): CbzMetadata? {
        val file = root / "ComicInfo.xml"
        if (!fileSystem.exists(file)) return null
        return runCatching {
            val document =
                org.jsoup.Jsoup.parse(
                    fileSystem.read(file) { readUtf8() },
                    "",
                    org.jsoup.parser.Parser
                        .xmlParser(),
                )
            val title = document.selectFirst("Title")?.text().orEmpty()
            val author =
                listOf("Writer", "Penciller", "Inker")
                    .mapNotNull { tag -> document.selectFirst(tag)?.text()?.takeIf(String::isNotBlank) }
                    .distinct()
                    .joinToString(", ")
            val tags =
                listOf("Genre", "Tags")
                    .flatMap { tag ->
                        document
                            .selectFirst(tag)
                            ?.text()
                            .orEmpty()
                            .split(',', ';')
                    }.map(String::trim)
                    .filter(String::isNotBlank)
                    .distinct()
            val notes = document.selectFirst("Notes")?.text().orEmpty()
            val chapters =
                CHAPTER_NOTES
                    .findAll(notes.removePrefix("Chapters: "))
                    .map { match ->
                        CbzChapter(
                            title = match.groupValues[1].trim(),
                            start = match.groupValues[2].toInt(),
                            end = match.groupValues[3].toInt(),
                        )
                    }.toList()
            CbzMetadata(title, author, tags, chapters)
        }.onFailure { error ->
            AppLogger.warning("Archive", "Could not parse ComicInfo.xml", error)
        }.getOrNull()
    }

    private fun LocalComic.orderedPages(chapterIds: Set<String>?): List<Path> =
        if (chapters.isEmpty()) {
            localLibrary.pages(this).filterNot { page -> page == localLibrary.cover(this) }
        } else {
            chapterIds()
                .filter { chapter -> chapter in downloadedChapters && (chapterIds == null || chapter in chapterIds) }
                .flatMap { chapter -> localLibrary.pages(this, chapter) }
        }

    private fun LocalComic.cbzMetadata(
        pages: List<Path>,
        selectedChapterIds: Set<String>?,
    ): JsonObject {
        var cursor = 1
        val ranges =
            buildJsonArray {
                chapterIds().filter { selectedChapterIds == null || it in selectedChapterIds }.forEach { chapterId ->
                    val count = localLibrary.pages(this@cbzMetadata, chapterId).size
                    if (count > 0) {
                        add(
                            buildJsonObject {
                                put("title", JsonPrimitive(chapterTitle(chapterId)))
                                put("start", JsonPrimitive(cursor))
                                put("end", JsonPrimitive(cursor + count - 1))
                            },
                        )
                        cursor += count
                    }
                }
            }
        return buildJsonObject {
            put("title", JsonPrimitive(title))
            put("author", JsonPrimitive(subtitle))
            put("tags", JsonArray(tags.map(::JsonPrimitive)))
            put("chapters", ranges)
            put("pageCount", JsonPrimitive(pages.size))
        }
    }

    private fun LocalComic.comicInfoXml(pageCount: Int): String =
        """<?xml version="1.0" encoding="utf-8"?><ComicInfo><Title>${title.xml()}</Title><Writer>${subtitle.xml()}</Writer><Genre>${
            tags.joinToString(
                ",",
            ).xml()
        }</Genre><PageCount>$pageCount</PageCount></ComicInfo>"""

    private fun LocalComic.chapterIds(): List<String> =
        chapters.flatMap { (key, value) -> if (value is JsonObject) value.keys else listOf(key) }

    private fun LocalComic.chapterTitle(id: String): String {
        chapters[id]?.let { return (it as? JsonPrimitive)?.contentOrNull ?: id }
        chapters.values.filterIsInstance<JsonObject>().forEach { group ->
            group[id]?.let { return (it as? JsonPrimitive)?.contentOrNull ?: id }
        }
        return id
    }

    private fun copyPage(
        source: Path,
        targetDirectory: Path,
        index: Int,
    ) {
        fileSystem.copy(source, targetDirectory / "${(index + 1).toString().padStart(5, '0')}.${source.extension()}")
    }

    private fun LocalComic.migrationMetadata(sourceDirectory: String): JsonObject =
        buildJsonObject {
            put("id", JsonPrimitive(comicId))
            put("sourceKey", JsonPrimitive(sourceKey))
            put("title", JsonPrimitive(title))
            put("subtitle", JsonPrimitive(subtitle))
            put("tags", JsonArray(tags.map(::JsonPrimitive)))
            put("directory", JsonPrimitive(directory))
            put("chapters", chapters)
            put("cover", JsonPrimitive(cover))
            put("comicType", JsonPrimitive(comicType))
            put("downloadedChapters", JsonArray(downloadedChapters.map(::JsonPrimitive)))
            put("createdAt", JsonPrimitive(createdAt))
            put("sourceDirectory", JsonPrimitive(sourceDirectory))
        }

    private fun addDirectoryToZip(
        zip: ZipOutputStream,
        directory: Path,
        prefix: String,
        comic: LocalComic,
    ) {
        var hasIndex = false
        val included = mutableSetOf<String>()

        fun walk(current: Path) {
            fileSystem.list(current).sortedBy { path -> path.name.lowercase() }.forEach { path ->
                if (current == directory && path.name.equals(CHAPTER_INDEX_FILE, ignoreCase = true)) hasIndex = true
                val metadata = fileSystem.metadata(path)
                if (metadata.isDirectory) {
                    walk(path)
                } else {
                    if (current.parent == directory && path.isChapterImage()) {
                        included += current.name
                    }
                    val relative = path.relativeTo(directory).toString().replace('\\', '/')
                    zip.putNextEntry(ZipEntry("$prefix/$relative"))
                    fileSystem.read(path) { inputStream().use { input -> input.copyTo(zip) } }
                    zip.closeEntry()
                }
            }
        }
        walk(directory)
        // Supply a portable index in the migration ZIP only. Existing index files are copied verbatim.
        if (hasIndex || included.isEmpty() || comic.downloadedChapters.isEmpty()) return
        val downloaded = comic.downloadedChapters.toSet()
        val names = linkedMapOf<String, JsonPrimitive>()
        ComicChapters.fromJson(comic.chapters)?.all?.forEach { chapter ->
            if (chapter.id !in downloaded) return@forEach
            val name = chapter.id.takeIf { it in included } ?: sanitizePathSegment(chapter.id)
            val title = chapter.title.trim()
            if (name in included && title.isNotEmpty() && name !in names) names[name] = JsonPrimitive(title)
        }
        if (names.isEmpty()) return
        val index = buildJsonObject { put("chapters", JsonObject(names)) }.toString()
        if (index.utf8Size() <= MAX_CHAPTER_INDEX_BYTES) zip.putText("$prefix/$CHAPTER_INDEX_FILE", index)
    }

    private fun copyDirectory(
        source: Path,
        target: Path,
    ) {
        require(fileSystem.metadata(source).symlinkTarget == null) {
            "Symbolic links are not supported while importing comics"
        }
        fileSystem.createDirectories(target)
        fileSystem.list(source).forEach { item ->
            val metadata = fileSystem.metadata(item)
            require(metadata.symlinkTarget == null) {
                "Symbolic links are not supported while importing comics"
            }
            val destination = target / item.name
            if (metadata.isDirectory) {
                copyDirectory(item, destination)
            } else {
                fileSystem.copy(item, destination)
            }
        }
    }

    private fun uniqueTarget(baseName: String): Path {
        var target = localLibrary.rootDirectory / baseName
        var suffix = 2
        while (fileSystem.exists(target)) target = localLibrary.rootDirectory / "$baseName ($suffix)".also { suffix++ }
        return target
    }

    private fun singleDirectoryOrSelf(root: Path): Path {
        val entries = fileSystem.list(root).filterNot { it.isFinderMetadata() }
        return if (entries.size == 1 && fileSystem.metadata(entries.single()).isDirectory) entries.single() else root
    }

    // Avoid sorting every page and querying the filesystem for images that cannot be the cover.
    private fun firstChapterImage(directory: Path): Path? {
        var first: Path? = null
        for (page in fileSystem.list(directory)) {
            if (!page.isChapterImage()) continue
            if (first != null && page.name.compareTo(first.name, ignoreCase = true) >= 0) continue
            if (fileSystem.metadata(page).isRegularFile) first = page
        }
        return first
    }

    private fun listImagesRecursively(root: Path): List<Path> {
        val result = mutableListOf<Path>()

        fun walk(directory: Path) {
            fileSystem.list(directory).forEach { path ->
                if (path.isFinderMetadata()) return@forEach
                val metadata = fileSystem.metadata(path)
                if (metadata.isDirectory) {
                    walk(path)
                } else if (metadata.isRegularFile && path.isChapterImage()) {
                    result += path
                }
            }
        }
        walk(root)
        return result.sortedBy { it.toString().lowercase() }
    }

    private fun safeArchiveTarget(
        root: Path,
        entryName: String,
    ): Path {
        val normalized = entryName.replace('\\', '/').split('/').filter { it.isNotBlank() && it != "." }
        require(normalized.size <= MAX_ARCHIVE_PATH_SEGMENTS) { "The archive path is nested too deeply" }
        require(normalized.none { it == ".." }) { "The archive contains an unsafe path" }
        return normalized.fold(root) { current, segment -> current / sanitizePathSegment(segment) }
    }

    private fun safeChildDirectory(
        root: Path,
        relativeName: String,
    ): Path {
        val normalized = relativeName.replace('\\', '/').split('/').filter { it.isNotBlank() && it != "." }
        require(normalized.isNotEmpty()) { "The download directory is blank" }
        require(normalized.size <= MAX_ARCHIVE_PATH_SEGMENTS) { "The download directory is nested too deeply" }
        require(normalized.none { it == ".." || ':' in it }) { "The download directory is unsafe" }
        return normalized.fold(root) { path, segment -> path / segment }
    }

    private fun Path.isInside(root: Path): Boolean =
        this == root ||
            runCatching { relativeTo(root) }
                .getOrNull()
                ?.segments
                ?.none { segment -> segment == ".." } == true

    private fun isSevenZip(path: Path): Boolean =
        runCatching {
            fileSystem.read(path) {
                val header = readByteArray(6)
                header.contentEquals(byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C))
            }
        }.getOrDefault(false)

    private suspend fun <T> result(
        operation: String,
        block: () -> T,
    ): AppResult<T> =
        withContext(Dispatchers.IO) {
            runCatching(block).fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { throwable ->
                    AppLogger.error("Archive", "$operation failed", throwable)
                    AppResult.Failure(throwable.message ?: "$operation failed", throwable)
                },
            )
        }
}

private data class CbzMetadata(
    val title: String,
    val author: String,
    val tags: List<String>,
    val chapters: List<CbzChapter>,
)

private data class CbzChapter(
    val title: String,
    val start: Int,
    val end: Int,
)

private fun ZipOutputStream.putText(
    name: String,
    value: String,
) {
    putNextEntry(ZipEntry(name))
    write(value.encodeToByteArray())
    closeEntry()
}

private fun Path.extension(): String = name.substringAfterLast('.', "jpg")

private fun Path.isChapterImage(): Boolean =
    !name.startsWith('.') && name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

private fun Path.isFinderMetadata(): Boolean = name == "__MACOSX" || name == ".DS_Store" || name.startsWith("._")

private fun Path.nameWithoutExtension(): String = name.substringBeforeLast('.')

private fun Path.mediaType(): String =
    when (extension().lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }

private fun String.xml(): String =
    replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun JsonObject.string(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

private fun JsonObject.stringList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { value -> (value as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun legacySourceKey(
    type: Int,
    sourceKeys: Collection<String>,
): String =
    sourceKeys.firstOrNull { sourceKey -> dartStringHash(sourceKey) == type }
        ?: when (type) {
            0 -> "local"
            1 -> "ehentai"
            2 -> "jm"
            3 -> "hitomi"
            4 -> "wnacg"
            6 -> "nhentai"
            else -> "legacy:$type"
        }

private fun ehViewerCategory(category: Int): String =
    when (category) {
        0x1 -> "MISC"
        0x2 -> "DOUJINSHI"
        0x4 -> "MANGA"
        0x8 -> "ARTISTCG"
        0x10 -> "GAMECG"
        0x20 -> "IMAGE SET"
        0x40 -> "COSPLAY"
        0x80 -> "ASIAN PORN"
        0x100 -> "NON-H"
        0x200 -> "WESTERN"
        0x400 -> "PRIVATE"
        else -> "UNKNOWN"
    }

private fun okio.BufferedSource.readAll(): ByteArray = readByteArray()

private fun copyLimited(
    input: InputStream,
    output: OutputStream,
    limit: Long,
): Long {
    require(limit >= 0) { "The extracted archive is too large" }
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        require(total <= limit) { "The extracted archive is too large" }
        output.write(buffer, 0, read)
    }
    return total
}

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "jpe", "png", "webp", "gif", "avif", "bmp")

private val CHAPTER_NOTES = Regex("(?:^|;\\s*)(.+?):\\s*(\\d+)-(\\d+)(?=;|$)")

private const val CHAPTER_INDEX_FILE = "venera_chapters.json"
private const val MAX_CHAPTER_INDEX_BYTES = 2L * 1_024 * 1_024
private const val MAX_ARCHIVE_ENTRIES = 100_000
private const val MAX_ARCHIVE_PATH_SEGMENTS = 256
private const val MAX_ARCHIVE_ENTRY_BYTES = 2L * 1_024 * 1_024 * 1_024
private const val MAX_ARCHIVE_TOTAL_BYTES = 8L * 1_024 * 1_024 * 1_024
