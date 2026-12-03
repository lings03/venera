package com.lings.venera.source

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.StoredComicSource
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReservedCollectionSourceTest {
    @Test
    fun allScriptMutationRoutesRejectReservedIdentityWithoutReplacingValidSource() =
        runBlocking {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/source.js") { exchange ->
                val bytes = code(COLLECTION_SOURCE_KEY, "2").encodeToByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
            try {
                withFixture { f ->
                    val url = "http://127.0.0.1:${server.address.port}/source.js"
                    val original = code("safe_source", "1", url)
                    assertIs<AppResult.Success<ComicSourceInfo>>(f.service.installCode("safe.js", original))
                    val originalBytes = FileSystem.SYSTEM.read(f.root / "comic_source" / "safe.js") { readByteString() }
                    val forged = code(COLLECTION_SOURCE_KEY, "2")
                    assertIs<AppResult.Failure>(f.service.installCode("reserved.js", forged))
                    assertFalse(FileSystem.SYSTEM.exists(f.root / "comic_source" / "reserved.js"))
                    assertIs<AppResult.Failure>(f.service.installCode("safe.js", forged))
                    assertIs<AppResult.Failure>(f.service.saveSourceCode("safe_source", forged))
                    assertIs<AppResult.Failure>(
                        f.service.install(SourceIndexEntry("Reserved", COLLECTION_SOURCE_KEY, "1", url = url), url),
                    )
                    assertIs<AppResult.Failure>(f.service.update("safe_source"))
                    assertEquals(
                        originalBytes,
                        FileSystem.SYSTEM.read(f.root / "comic_source" / "safe.js") { readByteString() },
                    )
                    assertEquals(
                        listOf("safe_source"),
                        f.service.sources.value
                            .map { it.key },
                    )
                    assertEquals(
                        "SAFE",
                        assertIs<AppResult.Success<ComicDetails>>(
                            f.service.loadDetails("safe_source", "comic"),
                        ).value.title,
                    )
                    assertTrue(
                        f.database.sources
                            .all()
                            .none { it.key == COLLECTION_SOURCE_KEY },
                    )
                }
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun cachedStartupAndReloadNeverExposeReservedSourceAndCannotForgeBuiltinFlag() =
        runBlocking {
            withFixture { f ->
                val original = code("safe_source", "1")
                assertIs<AppResult.Success<ComicSourceInfo>>(f.service.installCode("safe.js", original))
                val storedSafe =
                    f.service.sources.value
                        .single()
                f.database.sources.putData(
                    "safe_source",
                    SOURCE_INFO_CACHE_KEY,
                    AppJson.encodeToString(storedSafe.copy(isBuiltIn = true)),
                )
                f.service.close()
                val forged = code(COLLECTION_SOURCE_KEY, "1")
                FileSystem.SYSTEM.write(f.root / "comic_source" / "reserved.js") { writeUtf8(forged) }
                f.database.sources.put(
                    StoredComicSource(
                        COLLECTION_SOURCE_KEY,
                        "Reserved",
                        "1",
                        "reserved.js",
                        true,
                        forged.encodeUtf8().sha256().hex(),
                        1,
                    ),
                )
                f.database.sources.putData(
                    COLLECTION_SOURCE_KEY,
                    SOURCE_INFO_CACHE_KEY,
                    AppJson.encodeToString(
                        ComicSourceInfo(COLLECTION_SOURCE_KEY, "Reserved", "1", "reserved.js", isBuiltIn = true),
                    ),
                )
                f.service = f.newService()
                assertEquals(
                    listOf("safe_source"),
                    f.service.sources.value
                        .map { it.key },
                )
                assertFalse(
                    f.service.sources.value
                        .single()
                        .isBuiltIn,
                )
                f.service.reload()
                assertEquals(
                    listOf("safe_source"),
                    f.service.sources.value
                        .map { it.key },
                )
                assertFalse(
                    f.service.sources.value
                        .single()
                        .isBuiltIn,
                )
                assertIs<AppResult.Failure>(f.service.loadDetails(COLLECTION_SOURCE_KEY, "forged"))
                assertEquals(
                    "SAFE",
                    assertIs<AppResult.Success<ComicDetails>>(
                        f.service.loadDetails("safe_source", "comic"),
                    ).value.title,
                )
            }
        }

    private suspend fun withFixture(block: suspend (Fixture) -> Unit) {
        val f = Fixture()
        try {
            f.settings.load()
            block(f)
        } finally {
            f.service.close()
            f.network.close()
            f.cookies.close()
            f.database.close()
            FileSystem.SYSTEM.deleteRecursively(f.root)
        }
    }

    private class Fixture {
        val root = Files.createTempDirectory("venera-reserved-source-").toFile().toOkioPath()
        val platform = TestPlatformServices(root)
        val database = AppDatabase(platform.createDatabaseDriver())
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val cookies = DatabaseCookieStorage(database.database)
        val network = NetworkClient(cookies, settings.settings.value)
        var service = newService()

        fun newService(): ComicSourceService =
            createComicSourceService(platform, FileSystem.SYSTEM, network, database.sources, settings)
    }

    companion object {
        private fun code(
            key: String,
            version: String,
            updateUrl: String = "",
        ) = """
            class CollectionGuardSource extends ComicSource {
                name = "Reserved";
                key = "$key";
                version = "$version";
                url = "$updateUrl";
                comic = {
                    loadInfo: async id => ({title: "SAFE", cover: "", chapters: {one: "One"}}),
                    loadEp: async (id, chapter) => ["https://example.invalid/image"]
                };
            }
            """.trimIndent()
    }
}
