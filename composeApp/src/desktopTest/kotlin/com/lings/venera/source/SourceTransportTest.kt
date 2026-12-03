package com.lings.venera.source

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.createCustomImageProcessor
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class SourceTransportTest {
    @Test
    fun roundTripsLargeTextAndReservedKeysThroughSourceBridge() =
        runBlocking {
            withService { service ->
                val text = "\u4e2d\u6587 \u65e5\u672c\u8a9e 😀\u0000\n\\\"%+/?&=".repeat(8_000)
                val literal = JsonPrimitive(text).toString()
                val result =
                    service.evaluateJavaScript(
                        """
                        (() => {
                          const source = ComicSource.sources.transport;
                          const data = {
                            text: $literal,
                            "__venera_bridge_json__": '"ordinary json"',
                            "__venera_bridge_uri__": "%22ordinary%20uri%22"
                          };
                          source.saveData("payload", data);
                          const restored = source.loadData("payload");
                          if (restored.text !== data.text ||
                              restored.__venera_bridge_json__ !== data.__venera_bridge_json__ ||
                              restored.__venera_bridge_uri__ !== data.__venera_bridge_uri__) {
                            throw new Error("Bridge value changed");
                          }
                          return restored.text;
                        })()
                        """.trimIndent(),
                    )
                assertEquals(text, assertIs<AppResult.Success<String>>(result).value)
            }
        }

    @Test
    fun preservesConcurrentInvocationArgumentsAndMalformedSurrogates() =
        runBlocking {
            withService { service ->
                coroutineScope {
                    (0 until 12)
                        .map { index ->
                            async {
                                val keyword = "\u67e5\u8be2😀\u0000\"\\%+$index"
                                val comics =
                                    assertIs<AppResult.Success<ComicPage>>(
                                        service.search("transport", keyword),
                                    ).value
                                assertEquals(keyword, comics.comics.single().title)
                            }
                        }.awaitAll()
                }
                assertEquals(
                    "a\uFFFDz😀\uFFFD",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            "'a' + String.fromCharCode(0xD800) + 'z😀' + String.fromCharCode(0xDC00)",
                        ),
                    ).value,
                )
                val json =
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript("({value: String.fromCharCode(0xD800)})"),
                    ).value
                assertEquals(
                    "\uD800",
                    AppJson
                        .parseToJsonElement(json)
                        .jsonObject["value"]
                        ?.jsonPrimitive
                        ?.content,
                )
            }
        }

    @Test
    fun computesBinarySlicesAndKeepsEachInvocationIsolated() =
        runBlocking {
            withService { service ->
                val result =
                    service.evaluateJavaScript(
                        """
                        (async () => {
                          const values = await Promise.all(Array.from({length: 8}, (_, index) => compute(
                            "input => { const bytes = new Uint8Array(input); bytes[1]++; return bytes.subarray(1, 3); }",
                            new Uint8Array([99, index, 255, 88]).buffer
                          )));
                          if (!values.every((value, index) => {
                            const bytes = new Uint8Array(value);
                            return bytes.length === 2 && bytes[0] === index + 1 && bytes[1] === 255;
                          })) throw new Error("Binary slice changed");
                          const view = new DataView(new Uint8Array([99, 0, 255, 88]).buffer, 1, 2);
                          if (Convert.hexEncode(view) !== "00ff") throw new Error("Input slice changed");
                          if (Convert.hexEncode(new Uint8Array([99]).subarray(1)) !== "") {
                            throw new Error("Empty slice changed");
                          }
                          const isolated = "() => { globalThis.count = (globalThis.count || 0) + 1; return globalThis.count; }";
                          if (await compute(isolated) !== 1 || await compute(isolated) !== 1) {
                            throw new Error("Compute state leaked");
                          }
                          const payload = await compute("() => ({text: '\u4e2d\u6587 😀 %+', empty: null})");
                          return payload.text === "\u4e2d\u6587 😀 %+" && payload.empty === null;
                        })()
                        """.trimIndent(),
                    )
                assertEquals("true", assertIs<AppResult.Success<String>>(result, result.toString()).value)
            }
        }

    @Test
    fun imageResponseReturnsOnlyTheSelectedBytes() =
        runBlocking {
            withService { service ->
                val config =
                    assertIs<AppResult.Success<ImageLoadingConfig>>(
                        service.imageLoadingConfig("transport", "image", "comic", "chapter"),
                    ).value
                val callbackId = assertNotNull(config.responseCallbackId)
                try {
                    val processed =
                        service.processImageResponse("transport", callbackId, byteArrayOf(99, 0, -1, 88))
                    assertContentEquals(byteArrayOf(0, -1), assertIs<AppResult.Success<ByteArray>>(processed).value)
                } finally {
                    service.releaseImageCallbacks("transport", listOf(callbackId))
                }
            }
        }

    @Test
    fun repeatedComputeAndImageRuntimeLifecyclesCanOverlap() =
        runBlocking {
            withTimeout(30_000) {
                withService { service ->
                    coroutineScope {
                        (0 until 20)
                            .map { index ->
                                async(Dispatchers.Default) {
                                    val processor = createCustomImageProcessor()
                                    try {
                                        coroutineScope {
                                            val computed =
                                                async {
                                                    service.evaluateJavaScript(
                                                        """
                                                        (async () => {
                                                          const results = await Promise.all(Array.from({length: 8}, (_, index) =>
                                                            compute("value => new Uint8Array([value, 255]).buffer", index)
                                                          ));
                                                          return results.every((value, index) => {
                                                            const bytes = new Uint8Array(value);
                                                            return bytes.length === 2 && bytes[0] === index && bytes[1] === 255;
                                                          });
                                                        })()
                                                        """.trimIndent(),
                                                    )
                                                }
                                            repeat(2) {
                                                val image = byteArrayOf(index.toByte(), -1)
                                                assertContentEquals(
                                                    image,
                                                    processor.process(
                                                        image,
                                                        "async function processImage(image) { return image; }",
                                                        "comic",
                                                        "chapter",
                                                        index,
                                                        "transport",
                                                    ),
                                                )
                                            }
                                            val result = computed.await()
                                            assertEquals("true", assertIs<AppResult.Success<String>>(result).value)
                                        }
                                    } finally {
                                        processor.close()
                                    }
                                }
                            }.awaitAll()
                    }
                }
            }
        }

    private suspend fun withService(block: suspend (ComicSourceService) -> Unit) {
        val root =
            withContext(
                Dispatchers.IO,
            ) { Files.createTempDirectory("venera-source-transport-qa").toFile().toOkioPath() }
        val platform = TestPlatformServices(root)
        val fileSystem = FileSystem.SYSTEM
        val database = AppDatabase(platform.createDatabaseDriver())
        val settings = SettingsStore(fileSystem, root).also { it.load() }
        val cookies = DatabaseCookieStorage(database.database)
        val network = NetworkClient(cookies, settings.settings.value)
        val service =
            createComicSourceService(platform, fileSystem, network, database.sources, settings)
        try {
            service.initialize()
            assertIs<AppResult.Success<*>>(
                service.installCode(
                    "transport.js",
                    """
                    class TransportSource extends ComicSource {
                      name = "Transport";
                      key = "transport";
                      version = "1.0.0";
                      search = {
                        load: async keyword => {
                          await sendMessage({method: "delay", time: 1});
                          return {comics: [new Comic({id: "1", title: keyword, cover: ""})]};
                        }
                      };
                      comic = {
                        onImageLoad: () => ({
                          url: "https://example.test/image",
                          onResponse: buffer => new Uint8Array(buffer).subarray(1, 3)
                        })
                      };
                    }
                    """.trimIndent(),
                ),
            )
            block(service)
        } finally {
            service.close()
            network.close()
            cookies.close()
            database.close()
            fileSystem.deleteRecursively(root)
        }
    }
}
