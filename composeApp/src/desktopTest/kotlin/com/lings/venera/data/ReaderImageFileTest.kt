package com.lings.venera.data

import com.lings.venera.core.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ReaderImageFileTest {
    @Test
    fun networkAndVirtualKeysResolveToCacheBeforeAnyWindowsPathAccess() =
        runBlocking<Unit> {
            val file = Files.createTempFile("reader-image-", ".webp").toFile().toOkioPath()
            try {
                for (key in listOf(
                    "https://images.example/page.webp",
                    "//images.example/page.webp",
                    "venera-collection-cover:a:b",
                )) {
                    var loads = 0
                    assertEquals(
                        file,
                        resolveReaderImageFile(key, FileSystem.SYSTEM) {
                            loads++
                            AppResult.Success(file.toString())
                        },
                    )
                    assertEquals(1, loads)
                }
                assertEquals(
                    file,
                    resolveReaderImageFile(file.toString(), FileSystem.SYSTEM) {
                        error("Local image must not download")
                    },
                )
            } finally {
                FileSystem.SYSTEM.delete(file)
            }
        }

    @Test
    fun failuresAreReportedWithoutExposingUrlsToFileApisAndCancellationStillPropagates() =
        runBlocking<Unit> {
            val key = "https://images.example/page.webp"
            assertNull(resolveReaderImageFile(key, FileSystem.SYSTEM) { AppResult.Failure("Offline") })
            assertNull(resolveReaderImageFile(key, FileSystem.SYSTEM) { AppResult.Success(key) })
            assertNull(resolveReaderImageFile("not<a>path", FileSystem.SYSTEM) { AppResult.Failure("Missing") })
            assertFailsWith<CancellationException> {
                resolveReaderImageFile(key, FileSystem.SYSTEM) { throw CancellationException("Leaving reader") }
            }
        }
}
