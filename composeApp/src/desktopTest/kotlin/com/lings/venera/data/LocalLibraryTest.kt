package com.lings.venera.data

import com.lings.venera.model.LocalComic
import com.lings.venera.platform.AppPaths
import kotlinx.serialization.json.JsonObject
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalLibraryTest {
    @Test
    fun sortsPagesNaturallyAndCountsWithoutIncludingCover() {
        val root = Files.createTempDirectory("venera-local-library-test").toFile().toOkioPath()
        val fileSystem = FileSystem.SYSTEM
        val paths = AppPaths(dataDirectory = root / "app", cacheDirectory = root / "cache")
        val library = LocalLibrary(fileSystem, paths)
        val comic =
            LocalComic(
                comicId = "comic",
                title = "Comic",
                subtitle = "",
                tags = emptyList(),
                directory = "comic",
                chapters = JsonObject(emptyMap()),
                cover = "cover.jpg",
                comicType = 0,
                downloadedChapters = emptyList(),
                createdAt = 0,
            )
        val directory = library.comicDirectory(comic)
        try {
            fileSystem.createDirectories(directory)
            listOf("page10.jpg", "page2.jpg", "page1.jpg", "cover.jpg", ".hidden.jpg", "notes.txt").forEach { name ->
                fileSystem.write(directory / name) { writeUtf8(name) }
            }

            assertEquals(
                listOf("page1.jpg", "page2.jpg", "page10.jpg"),
                library.pages(comic).map { path -> path.name },
            )
            assertEquals(3, library.pageCount(comic))
        } finally {
            fileSystem.deleteRecursively(root)
        }
    }
}
