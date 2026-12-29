package com.lings.venera.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CachedMemberChapter
import com.lings.venera.model.CollectionMemberSnapshot
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.model.collectionChapterId
import com.lings.venera.model.newCollectionMember
import com.lings.venera.network.NetworkClient
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.AuthenticationResult
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.PickedFile
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.CollectionComicSourceService
import com.lings.venera.source.ComicSourceService
import com.lings.venera.source.SOURCE_BINDING_KEY
import com.lings.venera.source.SourceBinding
import com.lings.venera.source.SourceBindingState
import com.lings.venera.source.SourceRepository
import com.lings.venera.source.createComicSourceService
import com.lings.venera.source.encoded
import com.lings.venera.source.parseSourceBinding
import com.sun.net.httpserver.HttpServer
import io.ktor.http.Cookie
import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class DataSyncServiceTest {
    @Test
    fun connectionCreatesMissingSyncDirectoryWithoutDuplicatingSuffix() =
        runBlocking<Unit> {
            val server = InMemoryWebDavServer(initialDirectoryExists = false)
            val context = SyncTestContext(server.url + "venera///")
            try {
                assertIs<AppResult.Success<*>>(context.sync.testConnection())
                assertTrue(server.directoryExists)
                assertIs<AppResult.Success<*>>(context.sync.upload())
                assertEquals(1, server.putRequests)
            } finally {
                context.close()
                server.close()
            }
        }

    @Test
    fun firstUploadCreatesSyncDirectoryForSavedParentUrl() =
        runBlocking<Unit> {
            val server = InMemoryWebDavServer(initialDirectoryExists = false)
            val context = SyncTestContext(server.url)
            try {
                assertIs<AppResult.Success<*>>(context.sync.upload())
                assertTrue(server.directoryExists)
                assertEquals(1, server.putRequests)
            } finally {
                context.close()
                server.close()
            }
        }

    @Test
    fun downloadCreatesMissingSyncDirectoryInsteadOfFailing() =
        runBlocking<Unit> {
            val server = InMemoryWebDavServer(initialDirectoryExists = false)
            val context = SyncTestContext(server.url)
            try {
                val outcome = assertIs<AppResult.Success<DataSyncOutcome>>(context.sync.download())
                assertFalse(outcome.value.changed)
                assertTrue(server.directoryExists)
            } finally {
                context.close()
                server.close()
            }
        }

    @Test
    fun smallChangesOnlyTransferTheChunksThatChanged() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                remote.database.favorites.createFolder("Folder")
                repeat(2_000) { index ->
                    remote.database.favorites.add(
                        FavoriteItem(
                            folderName = "Folder",
                            comicId = "comic-$index",
                            sourceKey = "source",
                            title = "Favorite $index",
                            cover = "https://example.com/$index.jpg",
                            createdAt = index.toLong(),
                            displayOrder = index.toLong(),
                        ),
                    )
                }
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                val firstUpload = server.chunkPuts.get()
                assertTrue(firstUpload >= 10, "$firstUpload chunks")
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(
                    2_000,
                    local.database.favorites
                        .allItemsNow()
                        .size,
                )
                val firstDownload = server.chunkGets.get()

                remote.database.history.put(HistoryItem("read", "source", "Read", "cover", updatedAt = 1))
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                assertTrue(server.chunkPuts.get() - firstUpload <= 3, "${server.chunkPuts.get() - firstUpload}")
                assertTrue(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)
                assertTrue(server.chunkGets.get() - firstDownload <= 3, "${server.chunkGets.get() - firstDownload}")
                assertEquals(
                    listOf("read"),
                    local.database.history
                        .allNow()
                        .map(HistoryItem::comicId),
                )
                assertEquals(
                    2_000,
                    local.database.favorites
                        .allItemsNow()
                        .size,
                )
            }
        }

    @Test
    fun prunedRevisionsReleaseTheirChunksAfterTheGracePeriod() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                repeat(12) { index ->
                    remote.database.history.put(HistoryItem("comic-$index", "source", "C$index", "", updatedAt = 1))
                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                }
                // Young unused chunks may belong to an upload still in progress elsewhere.
                assertTrue(server.unreferencedChunks().isNotEmpty())

                server.ageChunks(2 * 86_400_000L)
                remote.database.history.put(HistoryItem("last", "source", "Last", "", updatedAt = 1))
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                assertEquals(10, server.files.size)
                assertTrue(server.unreferencedChunks().isEmpty())
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(
                    13,
                    local.database.history
                        .allNow()
                        .size,
                )
            }
        }

    @Test
    fun failedDirectoryCreationDoesNotUploadOrAdvanceSyncTime() =
        runBlocking<Unit> {
            for (status in listOf(403, 405)) {
                val server = InMemoryWebDavServer(initialDirectoryExists = false, directoryCreationStatus = status)
                val context = SyncTestContext(server.url)
                try {
                    val connection = assertIs<AppResult.Failure>(context.sync.testConnection())
                    assertTrue(connection.message.contains(status.toString()))
                    val upload = assertIs<AppResult.Failure>(context.sync.upload())
                    assertTrue(upload.message.contains(status.toString()))
                    assertFalse(server.directoryExists)
                    assertEquals(0, server.putRequests)
                    assertEquals(0L, context.settings.settings.value.lastSyncTime)
                } finally {
                    context.close()
                    server.close()
                }
            }
        }

    @Test
    fun collectionsSyncAsDefinitionsAndHistoryWithoutSyntheticScripts() =
        runBlocking<Unit> {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url, includeCollectionAdapter = true)
            val local = SyncTestContext(server.url, includeCollectionAdapter = true)
            try {
                val originalKey = ComicKey("original-book", "original-source")
                val reference = ComicReference(originalKey, "Original", "")
                val snapshot =
                    CollectionMemberSnapshot(
                        title = "Original",
                        cover = "",
                        chapters = listOf(CachedMemberChapter("chapter-a", "Chapter A")),
                    )
                val member = newCollectionMember(reference).copy(snapshot = snapshot)
                val created =
                    assertIs<AppResult.Success<ComicCollection>>(
                        remote.collectionRepository.create("Volumes", listOf(member)),
                    ).value
                assertTrue(
                    remote.synchronizedSources.sources.value
                        .any { it.isBuiltIn },
                )
                remote.database.favorites.createFolder("Collections")
                remote.database.favorites.add(
                    FavoriteItem(
                        "Collections",
                        created.id,
                        COLLECTION_SOURCE_KEY,
                        created.name,
                        "",
                        createdAt = 1,
                        displayOrder = 0,
                    ),
                )
                val token = collectionChapterId(member, "chapter-a")
                val history =
                    HistoryItem(
                        created.id,
                        COLLECTION_SOURCE_KEY,
                        created.name,
                        "",
                        updatedAt = 1,
                        chapterId = token,
                        chapterIndex = 1,
                        pageIndex = 7,
                    )
                remote.database.history.put(history)
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                val payload = server.latestSnapshot()
                assertFalse(COLLECTION_SOURCE_KEY in payload.getValue("sourceEnabled").jsonObject)
                assertTrue(payload.getValue("sourceFiles").jsonObject.isEmpty())
                assertFalse(payload.getValue("sourceData").toString().contains(COLLECTION_SOURCE_KEY))
                val sharedFields =
                    payload
                        .getValue("settings")
                        .jsonObject
                        .getValue("settings")
                        .jsonObject
                assertTrue("comicCollections" in sharedFields)
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(created, local.collectionRepository.find(created.id))
                assertEquals(listOf(history), local.database.history.allNow())
                val favoriteSource =
                    local.database.favorites
                        .allItemsNow()
                        .single()
                        .sourceKey
                assertEquals(COLLECTION_SOURCE_KEY, favoriteSource)
                assertTrue(
                    local.database.sources
                        .all()
                        .none { it.key == COLLECTION_SOURCE_KEY },
                )
                assertTrue(
                    local.database.downloads
                        .allNow()
                        .isEmpty(),
                )
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun legacySyncOmissionPreservesCollectionsWhenServiceHasBuiltinSource() =
        runBlocking<Unit> {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url, includeCollectionAdapter = true)
            try {
                val created =
                    assertIs<AppResult.Success<ComicCollection>>(
                        local.collectionRepository.create("Local definition"),
                    ).value
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                server.replaceOnlySnapshot { payload ->
                    val settings = payload.getValue("settings").jsonObject
                    val fields = JsonObject(settings.getValue("settings").jsonObject - "comicCollections")
                    JsonObject(payload + ("settings" to JsonObject(settings + ("settings" to fields))))
                }
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(created, local.collectionRepository.find(created.id))
                assertTrue(
                    local.synchronizedSources.sources.value
                        .any { it.isBuiltIn },
                )
                assertTrue(
                    local.database.sources
                        .all()
                        .none { it.key == COLLECTION_SOURCE_KEY },
                )
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun repositoryExclusionsOmitBindingsFromUploads() =
        runBlocking {
            SOURCE_REPOSITORY_EXCLUSIONS.forEach { exclusion ->
                withSyncPeers { server, remote, _ ->
                    remote.installSyncSource(binding = testBinding("private").encoded())
                    remote.database.sources.putData(SYNC_SOURCE_KEY, "value", "\"shared\"")
                    remote.settings.update { it.copy(disableSyncFields = exclusion) }

                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                    val data = server.onlySnapshot().getValue("sourceData").jsonArray
                    assertFalse(data.any { it.jsonObject.getValue("key") == JsonPrimitive(SOURCE_BINDING_KEY) })
                    assertTrue(data.any { it.jsonObject.getValue("key") == JsonPrimitive("value") })
                    assertEquals(
                        listOf(JsonPrimitive(SYNC_SOURCE_KEY)),
                        server
                            .onlySnapshot()
                            .getValue("redactedSourceBindings")
                            .jsonArray
                            .toList(),
                    )
                    assertEquals(testBinding("private").encoded(), remote.binding())
                }
            }
        }

    @Test
    fun redactedUploadBlocksLegacyFallbackOnFreshReceiver() =
        runBlocking {
            SOURCE_REPOSITORY_EXCLUSIONS.forEach { exclusion ->
                withSyncPeers { server, remote, local ->
                    remote.installSyncSource(
                        binding = testBinding("private").encoded(),
                        updateUrl = server.url + "fallback.js",
                    )
                    remote.installSyncSource(key = "legacy_source", updateUrl = server.url + "legacy.js")
                    remote.settings.update { it.copy(disableSyncFields = exclusion) }
                    server.files["fallback.js"] = syncSource(SYNC_SOURCE_KEY, version = "9.0.0").encodeToByteArray()
                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                    assertFalse(server.onlySnapshot().toString().contains("private.example"))

                    assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                    assertEquals("null", local.binding())
                    assertEquals(SourceBindingState.Invalid, local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                    assertIs<AppResult.Failure>(local.sources.update(SYNC_SOURCE_KEY))
                    assertNull(server.getRequests["fallback.js"])
                    assertNull(local.database.sources.getData("legacy_source", SOURCE_BINDING_KEY))
                    assertEquals(SourceBindingState.Unbound, local.sources.sourceBindings.value["legacy_source"])
                }
            }
        }

    @Test
    fun redactedUploadPreservesReceiverBinding() =
        runBlocking {
            listOf(testBinding("local").encoded(), "{broken").forEach { original ->
                withSyncPeers { _, remote, local ->
                    remote.installSyncSource(binding = testBinding("private").encoded())
                    local.installSyncSource(binding = original)
                    remote.settings.update { it.copy(disableSyncFields = "comicSourceRepositories") }
                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                    assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                    assertEquals(original, local.binding())
                    assertEquals(parseSourceBinding(original), local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                }
            }
        }

    @Test
    fun repositoryExclusionsPreserveLocalBindingWhileOtherSourceDataSyncs() =
        runBlocking {
            SOURCE_REPOSITORY_EXCLUSIONS.forEach { exclusion ->
                withSyncPeers { _, remote, local ->
                    remote.installSyncSource(binding = testBinding("remote").encoded())
                    local.installSyncSource(binding = testBinding("local").encoded())
                    remote.database.sources.putData(SYNC_SOURCE_KEY, "value", "\"remote\"")
                    local.database.sources.putData(SYNC_SOURCE_KEY, "value", "\"local\"")
                    local.settings.update { it.copy(disableSyncFields = exclusion) }
                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                    assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                    assertEquals(testBinding("local").encoded(), local.binding())
                    assertEquals("\"remote\"", local.database.sources.getData(SYNC_SOURCE_KEY, "value"))
                }
            }
        }

    @Test
    fun olderSnapshotWithoutBindingPreservesPinAndUsesPinnedUpdateUrl() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                val repository = SourceRepository("pinned", "Pinned", server.url + "index.json")
                val binding = SourceBinding(repository.id, repository.url, server.url + "pinned.js")
                listOf(remote, local).forEach { context ->
                    context.settings.update { it.copy(comicSourceRepositories = listOf(repository)) }
                    context.installSyncSource(updateUrl = server.url + "fallback.js")
                }
                local.database.sources.putData(SYNC_SOURCE_KEY, SOURCE_BINDING_KEY, binding.encoded())
                local.sources.reload()
                server.files["index.json"] =
                    """[{"key":"$SYNC_SOURCE_KEY","name":"Pinned","version":"2.0.0","url":"pinned.js"}]"""
                        .encodeToByteArray()
                server.files["pinned.js"] = syncSource(SYNC_SOURCE_KEY, version = "2.0.0").encodeToByteArray()
                server.files["fallback.js"] = syncSource(SYNC_SOURCE_KEY, version = "9.0.0").encodeToByteArray()
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                server.replaceOnlySnapshot { JsonObject(it - "redactedSourceBindings") }

                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(binding.encoded(), local.binding())
                assertIs<AppResult.Success<*>>(local.sources.update(SYNC_SOURCE_KEY))

                assertEquals(1, server.getRequests["pinned.js"])
                assertNull(server.getRequests["fallback.js"])
                assertEquals(
                    "2.0.0",
                    local.sources.sources.value
                        .single()
                        .version,
                )
                assertEquals(binding.encoded(), local.binding())
            }
        }

    @Test
    fun explicitRemoteBindingReplacesExistingPinWhenNotExcluded() =
        runBlocking {
            withSyncPeers { _, remote, local ->
                val remoteBinding = testBinding("remote").encoded()
                remote.installSyncSource(binding = remoteBinding)
                local.installSyncSource(binding = testBinding("local").encoded())
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                assertEquals(remoteBinding, local.binding())
                assertEquals(parseSourceBinding(remoteBinding), local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
            }
        }

    @Test
    fun malformedLocalBindingSurvivesOlderSnapshotAndRemainsFailClosed() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                val malformed = "{broken"
                remote.installSyncSource(updateUrl = server.url + "fallback.js")
                local.installSyncSource(binding = malformed, updateUrl = server.url + "fallback.js")
                server.files["fallback.js"] = syncSource(SYNC_SOURCE_KEY, version = "9.0.0").encodeToByteArray()
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                assertEquals(malformed, local.binding())
                assertEquals(SourceBindingState.Invalid, local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                assertIs<AppResult.Failure>(local.sources.update(SYNC_SOURCE_KEY))
                assertNull(server.getRequests["fallback.js"])
            }
        }

    @Test
    fun malformedRemoteBindingIsKeptVerbatimAndRemainsFailClosed() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                val malformed = "{broken"
                remote.installSyncSource(binding = malformed, updateUrl = server.url + "fallback.js")
                local.installSyncSource(binding = testBinding("local").encoded())
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                assertEquals(malformed, local.binding())
                assertEquals(SourceBindingState.Invalid, local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                assertIs<AppResult.Failure>(local.sources.update(SYNC_SOURCE_KEY))
                assertNull(server.getRequests["fallback.js"])
            }
        }

    @Test
    fun excludedIncomingPinCreatesTombstoneButLegacyNewSourceStaysUnbound() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                remote.installSyncSource(
                    binding = testBinding("remote").encoded(),
                    updateUrl =
                        server.url + "fallback.js",
                )
                remote.installSyncSource(key = "legacy_source", updateUrl = server.url + "legacy.js")
                local.settings.update { it.copy(disableSyncFields = "comicSourceRepositories") }
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                assertEquals("null", local.binding())
                assertEquals(SourceBindingState.Invalid, local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                assertIs<AppResult.Failure>(local.sources.update(SYNC_SOURCE_KEY))
                assertNull(server.getRequests["fallback.js"])
                assertNull(local.database.sources.getData("legacy_source", SOURCE_BINDING_KEY))
                assertEquals(SourceBindingState.Unbound, local.sources.sourceBindings.value["legacy_source"])
            }
        }

    @Test
    fun removingSynchronizedSourceDoesNotResurrectItsBinding() =
        runBlocking {
            listOf("", "comicSourceRepositories").forEach { exclusion ->
                withSyncPeers { _, remote, local ->
                    local.installSyncSource(binding = testBinding("local").encoded())
                    local.settings.update { it.copy(disableSyncFields = exclusion) }
                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                    assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                    assertTrue(
                        local.sources.sources.value
                            .isEmpty(),
                    )
                    assertTrue(
                        local.database.sources
                            .all()
                            .isEmpty(),
                    )
                    assertNull(local.binding())
                }
            }
        }

    @Test
    fun reloadInitializationWritesAreComparedAgainstActualSourceData() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                remote.installSyncSource()
                local.installSyncSource(binding = testBinding("local").encoded())
                listOf(remote, local).forEach {
                    it.database.sources.putData(SYNC_SOURCE_KEY, "reloads", "0")
                }
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                val replacement =
                    syncSource(SYNC_SOURCE_KEY).replace(
                        "this.saveData(\"initialized\", this.loadData(\"value\"))",
                        "this.saveData(\"reloads\", (this.loadData(\"reloads\") || 0) + 1)",
                    )
                server.replaceOnlySnapshot { snapshot ->
                    JsonObject(
                        snapshot +
                            ("sourceFiles" to JsonObject(mapOf("$SYNC_SOURCE_KEY.js" to JsonPrimitive(replacement)))),
                    )
                }

                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())

                assertEquals("1", local.database.sources.getData(SYNC_SOURCE_KEY, "reloads"))
                assertEquals(testBinding("local").encoded(), local.binding())
            }
        }

    @Test
    fun failedDownloadRestoresExactAbsentBoundAndMalformedBindings() =
        runBlocking {
            listOf(null, testBinding("local").encoded(), "{broken").forEach { original ->
                listOf("", "comicSourceRepositories").forEach { exclusion ->
                    withSyncPeers(beforeLocalReload = { attempt ->
                        if (attempt == 2) error("Injected post-apply reload failure")
                    }) { _, remote, local ->
                        remote.installSyncSource(binding = testBinding("remote").encoded(), version = "2.0.0")
                        local.installSyncSource(binding = original)
                        local.settings.update { it.copy(disableSyncFields = exclusion) }
                        local.database.sources.putData(SYNC_SOURCE_KEY, "value", "\"local\"")
                        assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())

                        assertIs<AppResult.Failure>(local.sync.download())

                        assertEquals(original, local.binding())
                        assertEquals(parseSourceBinding(original), local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                        assertEquals(
                            "1.0.0",
                            local.sources.sources.value
                                .single()
                                .version,
                        )
                        assertEquals("\"local\"", local.database.sources.getData(SYNC_SOURCE_KEY, "value"))
                        assertEquals(0L, local.settings.settings.value.lastSyncTime)
                    }
                }
            }
        }

    @Test
    fun cancellationRestoresExactBindingBeforeItPropagates() =
        runBlocking {
            listOf(null, testBinding("local").encoded()).forEach { original ->
                val applying = CompletableDeferred<Unit>()
                withSyncPeers(beforeLocalReload = { attempt ->
                    if (attempt == 2) {
                        applying.complete(Unit)
                        awaitCancellation()
                    }
                }) { _, remote, local ->
                    remote.installSyncSource(binding = testBinding("remote").encoded(), version = "2.0.0")
                    local.installSyncSource(binding = original)
                    assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                    val download = async { local.sync.download() }
                    withTimeout(5_000.milliseconds) { applying.await() }

                    download.cancelAndJoin()

                    assertTrue(download.isCancelled)
                    assertEquals(original, local.binding())
                    assertEquals(parseSourceBinding(original), local.sources.sourceBindings.value[SYNC_SOURCE_KEY])
                    assertEquals(
                        "1.0.0",
                        local.sources.sources.value
                            .single()
                            .version,
                    )
                    assertEquals(0L, local.settings.settings.value.lastSyncTime)
                    assertEquals(DataSyncPhase.Idle, local.sync.status.value.phase)
                }
            }
        }

    @Test
    fun excludedSearchHistoryIsOmittedAndCannotBeOverwrittenByDownload() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                remote.settings.addSearchHistory("remote-query")
                remote.settings.update { it.copy(color = "green") }
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                local.settings.update { it.copy(disableSyncFields = "searchHistory,color", color = "purple") }
                local.settings.addSearchHistory("private-query")
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(listOf("private-query"), local.settings.searchHistory.value)
                assertEquals("purple", local.settings.settings.value.color)
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.upload())
                val payload =
                    server.latestSnapshot()
                val snapshot = payload.getValue("settings").jsonObject
                assertFalse("searchHistory" in snapshot)
                assertFalse("color" in snapshot.getValue("settings").jsonObject)
                assertFalse("webdav" in snapshot.getValue("settings").jsonObject)
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun readingStatisticsMergeAcrossDevicesWithoutDoubleCounting() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                remote.database.readingStats.add(
                    listOf(
                        ReadingStatEntry(
                            "2026-11-14",
                            "shared",
                            "source",
                            "Shared",
                            durationMs = 600_000,
                            lastReadTime = 10,
                        ),
                        ReadingStatEntry(
                            "2026-11-14",
                            "remote",
                            "source",
                            "Remote",
                            durationMs = 60_000,
                            lastReadTime = 11,
                        ),
                    ),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                local.database.readingStats.add(
                    listOf(
                        ReadingStatEntry(
                            "2026-11-15",
                            "local",
                            "source",
                            "Local",
                            durationMs = 30_000,
                            lastReadTime = 12,
                        ),
                    ),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(
                    listOf("remote", "shared", "local"),
                    local.database.readingStats
                        .allNow()
                        .map { it.comicId },
                )

                // The same session now exists on both devices; another round must not add it twice.
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.upload())
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.download())
                val shared =
                    remote.database.readingStats
                        .allNow()
                        .single { it.comicId == "shared" }
                assertEquals(600_000L, shared.durationMs)
                assertEquals(
                    3,
                    remote.database.readingStats
                        .allNow()
                        .size,
                )
                val payload =
                    server.latestSnapshot()
                assertTrue("readingStatistics" in payload)
            }
        }

    @Test
    fun excludedOrMissingReadingStatisticsLeaveLocalRowsAlone() =
        runBlocking {
            withSyncPeers { server, remote, local ->
                remote.database.readingStats.add(
                    listOf(
                        ReadingStatEntry(
                            "2026-11-14",
                            "remote",
                            "source",
                            "Remote",
                            durationMs = 60_000,
                            lastReadTime = 1,
                        ),
                    ),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                // A snapshot from a build without statistics still decodes and changes nothing.
                server.replaceOnlySnapshot { snapshot -> JsonObject(snapshot - "readingStatistics") }
                local.database.readingStats.add(
                    listOf(
                        ReadingStatEntry("2026-11-15", "mine", "source", "Mine", durationMs = 1_000, lastReadTime = 2),
                    ),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download())
                assertEquals(
                    listOf("mine"),
                    local.database.readingStats
                        .allNow()
                        .map { it.comicId },
                )

                local.settings.update { it.copy(disableSyncFields = "readingStatistics") }
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.upload())
                val payload =
                    server.latestSnapshot()
                assertFalse("readingStatistics" in payload)
            }
        }

    @Test
    fun onlyParticipatingSearchHistoryChangesTriggerAutoUpload() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val context = SyncTestContext(server.url, autoUploadDelayMillis = 50)
            try {
                context.settings.update { it.copy(disableSyncFields = "searchHistory,color") }
                context.sync.start(downloadOnStart = false)
                delay(150.milliseconds)
                context.settings.addSearchHistory("excluded-query")
                context.settings.update { it.copy(color = "green") }
                delay(200.milliseconds)
                assertEquals(0, server.putRequests)
                context.settings.update { it.copy(disableSyncFields = "color") }
                withTimeout(2_000.milliseconds) {
                    while (server.putRequests == 0) delay(10.milliseconds)
                }
                delay(100.milliseconds)
                val before = server.putRequests
                context.settings.addSearchHistory("included-query")
                withTimeout(2_000.milliseconds) {
                    while (server.putRequests == before) delay(10.milliseconds)
                }
                val payload =
                    server.latestSnapshot()
                assertTrue(
                    payload
                        .getValue(
                            "settings",
                        ).jsonObject
                        .getValue("searchHistory")
                        .toString()
                        .contains("included-query"),
                )
            } finally {
                context.close()
                server.close()
            }
        }

    @Test
    fun legacyArchiveCannotBypassLocalExclusions() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val context = SyncTestContext(server.url)
            try {
                context.settings.update { it.copy(disableSyncFields = "searchHistory") }
                context.settings.addSearchHistory("private-query")
                server.files["9999999999999.venera"] = byteArrayOf(0x50, 0x4b, 0x03, 0x04)
                val result = assertIs<AppResult.Failure>(context.sync.download())
                assertIs<LegacySyncExclusionsException>(result.throwable)
                assertFalse(context.sync.status.value.restartRequired)
                assertEquals(listOf("private-query"), context.settings.searchHistory.value)
            } finally {
                context.close()
                server.close()
            }
        }

    @Test
    fun exclusionSaveWaitsForLegacyStagingAndCannotBypassPendingRestore() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val staging = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val context =
                SyncTestContext(server.url, stageRestoreAction = {
                    staging.complete(Unit)
                    release.await()
                    AppResult.Success(Unit)
                })
            try {
                server.files["9999999999999.venera"] = byteArrayOf(0x50, 0x4b, 0x03, 0x04)
                val download = async { context.sync.download() }
                withTimeout(2_000.milliseconds) { staging.await() }
                val edit = async { runCatching { context.sync.updateExclusions("searchHistory") } }
                delay(50.milliseconds)
                assertFalse(edit.isCompleted)
                release.complete(Unit)
                assertTrue(assertIs<AppResult.Success<DataSyncOutcome>>(download.await()).value.restartRequired)
                assertIs<SyncExclusionsRestorePendingException>(edit.await().exceptionOrNull())
                assertEquals("", context.settings.settings.value.disableSyncFields)
                assertIs<AppResult.Failure>(context.sync.upload())
                assertTrue(context.sync.status.value.restartRequired)
            } finally {
                release.complete(Unit)
                context.close()
                server.close()
            }
        }

    @Test
    fun configuredWebDavRequiresExplicitAutoSyncOptIn() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val context = SyncTestContext(server.url, autoUploadDelayMillis = 50, autoSyncEnabled = null)
            try {
                assertFalse(context.sync.isAutoSyncEnabled)
                context.sync.start(downloadOnStart = false)
                context.settings.update { it.copy(color = "red") }
                delay(150.milliseconds)
                assertEquals(0, server.putRequests)
                context.sync.setAutoSyncEnabled(true)
                delay(150.milliseconds)
                assertEquals(0, server.putRequests)
                context.settings.update { it.copy(color = "green") }
                withTimeout(2_000.milliseconds) {
                    while (server.putRequests == 0) delay(10.milliseconds)
                }
                context.sync.setAutoSyncEnabled(false)
                val uploaded = server.putRequests
                context.settings.update { it.copy(color = "blue") }
                delay(150.milliseconds)
                assertEquals(uploaded, server.putRequests)
            } finally {
                context.sync.stopAndAwaitIdle()
                context.close()
                server.close()
            }
        }

    @Test
    fun uploadsAndRestoresRecordLevelSnapshotWithoutOverwritingDeviceSettings() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val first = SyncTestContext(server.url)
            val second = SyncTestContext(server.url)
            try {
                first.database.history.put(
                    HistoryItem(
                        comicId = "comic-1",
                        sourceKey = "source-1",
                        title = "History",
                        cover = "cover",
                        updatedAt = 100,
                    ),
                )
                first.database.favorites.createFolder("Folder")
                first.database.favorites.add(
                    FavoriteItem(
                        folderName = "Folder",
                        comicId = "comic-1",
                        sourceKey = "source-1",
                        title = "Favorite",
                        cover = "cover",
                        createdAt = 100,
                        displayOrder = 0,
                    ),
                )
                first.database.readLater.put(
                    ReadLaterItem("later", "source-1", "Later", "cover", addedAt = 100),
                )
                first.cookies.addCookie(Url("https://example.com"), Cookie("session", "token"))
                first.settings.update { it.copy(themeMode = "dark", proxy = "first-proxy") }
                assertIs<AppResult.Success<*>>(
                    first.sources.installCode("sync.js", syncSource("sync_source")),
                )
                first.sources.setEnabled("sync_source", false)
                first.database.sources.putData("sync_source", "value", "\"remote\"")
                first.sources.reload()

                assertIs<AppResult.Success<DataSyncOutcome>>(first.sync.upload())
                assertTrue(
                    server.files.keys
                        .single()
                        .endsWith(".json"),
                )
                assertTrue(server.chunks.isNotEmpty())

                second.database.history.put(
                    HistoryItem("old", "old", "Old", "old", updatedAt = 1),
                )
                second.settings.update { it.copy(themeMode = "light", proxy = "device-proxy") }
                assertIs<AppResult.Success<*>>(
                    second.sources.installCode("sync.js", syncSource("sync_source")),
                )
                assertIs<AppResult.Success<*>>(
                    second.sources.installCode("local.js", syncSource("local_source")),
                )
                second.database.sources.putData("sync_source", "value", "\"local\"")
                second.sources.reload()
                val outcome = assertIs<AppResult.Success<DataSyncOutcome>>(second.sync.download()).value

                assertTrue(outcome.changed)
                assertEquals(
                    listOf("comic-1"),
                    second.database.history
                        .allNow()
                        .map(HistoryItem::comicId),
                )
                assertEquals(
                    listOf("Folder"),
                    second.database.favorites
                        .allFoldersNow()
                        .map { it.name },
                )
                assertEquals(
                    "later",
                    second.database.readLater
                        .allNow()
                        .single()
                        .comicId,
                )
                assertEquals("dark", second.settings.settings.value.themeMode)
                assertEquals("device-proxy", second.settings.settings.value.proxy)
                assertEquals(
                    "token",
                    second.cookies
                        .get(Url("https://example.com"))
                        .single()
                        .value,
                )
                assertEquals(
                    listOf("sync_source"),
                    second.sources.sources.value
                        .map { source -> source.key },
                )
                assertEquals(
                    false,
                    second.sources.sources.value
                        .single()
                        .enabled,
                )
                assertEquals("\"remote\"", second.database.sources.getData("sync_source", "value"))
                assertEquals("\"remote\"", second.database.sources.getData("sync_source", "initialized"))
                assertEquals(
                    listOf("sync_source"),
                    second.database.sources
                        .all()
                        .map { source -> source.key },
                )
            } finally {
                first.close()
                second.close()
                server.close()
            }
        }

    @Test
    fun downloadingWhileObservedDoesNotUploadTheRestoredSnapshotAgain() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val first = SyncTestContext(server.url, autoUploadDelayMillis = 50)
            val second = SyncTestContext(server.url, autoUploadDelayMillis = 50)
            try {
                first.database.history.put(
                    HistoryItem("remote", "source", "Remote", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(first.sync.upload())
                assertEquals(1, server.putRequests)

                second.sync.start()
                withTimeout(2_000.milliseconds) {
                    while (second.database.history
                            .allNow()
                            .none { item -> item.comicId == "remote" }
                    ) {
                        delay(10.milliseconds)
                    }
                }
                delay(150.milliseconds)

                assertEquals(1, server.putRequests)
            } finally {
                first.close()
                second.close()
                server.close()
            }
        }

    @Test
    fun staleLegacyVersionDoesNotOverwriteMigratedLocalData() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                remote.settings.update { settings -> settings.copy(dataVersion = 7) }
                remote.database.history.put(
                    HistoryItem("remote", "source", "Remote", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                server.renameOnlyFile("20-7.venera")

                local.settings.update { settings -> settings.copy(dataVersion = 7) }
                local.database.history.put(
                    HistoryItem("local", "source", "Local", "cover", updatedAt = 2),
                )
                val outcome = assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value

                assertFalse(outcome.changed)
                assertEquals(
                    listOf("local"),
                    local.database.history
                        .allNow()
                        .map(HistoryItem::comicId),
                )
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun newerLegacyVersionIsDownloaded() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                remote.settings.update { settings -> settings.copy(dataVersion = 8) }
                remote.database.history.put(
                    HistoryItem("remote", "source", "Remote", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                server.renameOnlyFile("20-8.venera")

                local.settings.update { settings -> settings.copy(dataVersion = 7) }
                local.database.history.put(
                    HistoryItem("local", "source", "Local", "cover", updatedAt = 2),
                )
                val outcome = assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value

                assertTrue(outcome.changed)
                assertEquals(
                    listOf("remote"),
                    local.database.history
                        .allNow()
                        .map(HistoryItem::comicId),
                )
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun identicalNewerSnapshotSkipsDatabaseReplacement() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                remote.database.history.put(
                    HistoryItem("shared", "source", "Shared", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                assertTrue(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)

                server.copyOnlyFileToNewerRevision()
                val outcome = assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value

                assertFalse(outcome.changed)
                assertEquals(
                    listOf("shared"),
                    local.database.history
                        .allNow()
                        .map(HistoryItem::comicId),
                )
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun uploadsUseRevisionNamesAndRepeatDownloadsAreSkipped() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                remote.database.history.put(
                    HistoryItem("remote", "source", "Remote", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                val first = assertNotNull(SyncFileNames.parse(server.files.keys.single()))
                assertEquals(1L, first.revision)

                assertTrue(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)
                assertFalse(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)
                assertEquals(1, server.getRequests[first.name])

                local.database.history.put(
                    HistoryItem("local", "source", "Local", "cover", updatedAt = 2),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.upload())
                val newest =
                    server.files.keys
                        .mapNotNull { SyncFileNames.parse(it) }
                        .maxWith(REMOTE_FILE_COMPARATOR)
                assertEquals(2L, newest.revision)
                // The uploader treats its own snapshot as current and never fetches it.
                assertFalse(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)
                assertNull(server.getRequests[newest.name])
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun revisionOrderingIgnoresUploaderClock() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val fastClock = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                fastClock.database.history.put(
                    HistoryItem("future", "source", "Future", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(fastClock.sync.upload())
                // A device whose clock runs years ahead.
                server.renameOnlyFile(SyncFileNames.format(1, 9_999_999_999_999, "fast"))
                assertTrue(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)

                local.database.history.put(
                    HistoryItem("later", "source", "Later", "cover", updatedAt = 2),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.upload())
                assertTrue(assertIs<AppResult.Success<DataSyncOutcome>>(fastClock.sync.download()).value.changed)

                assertEquals(
                    setOf("future", "later"),
                    fastClock.database.history
                        .allNow()
                        .map(HistoryItem::comicId)
                        .toSet(),
                )
            } finally {
                fastClock.close()
                local.close()
                server.close()
            }
        }

    @Test
    fun laggingDeviceAutoUploadAppliesNewerRevisionInsteadOfOverwriting() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val ahead = SyncTestContext(server.url)
            val lagging = SyncTestContext(server.url)
            try {
                ahead.database.history.put(
                    HistoryItem("shared", "source", "Shared", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(ahead.sync.upload())
                assertIs<AppResult.Success<DataSyncOutcome>>(lagging.sync.download())

                ahead.database.history.put(
                    HistoryItem("newer", "source", "Newer", "cover", updatedAt = 2),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(ahead.sync.upload())
                assertEquals(2, server.putRequests)

                lagging.database.history.put(
                    HistoryItem("stale", "source", "Stale", "cover", updatedAt = 3),
                )
                val outcome = assertIs<AppResult.Success<DataSyncOutcome>>(lagging.sync.autoUpload()).value

                assertTrue(outcome.changed)
                assertEquals(2, server.putRequests)
                assertEquals(
                    setOf("shared", "newer"),
                    lagging.database.history
                        .allNow()
                        .map(HistoryItem::comicId)
                        .toSet(),
                )

                // Once caught up, the next automatic upload goes out above the remote revision.
                lagging.database.history.put(
                    HistoryItem("next", "source", "Next", "cover", updatedAt = 4),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(lagging.sync.autoUpload())
                assertEquals(3, server.putRequests)
                val newest =
                    server.files.keys
                        .mapNotNull { SyncFileNames.parse(it) }
                        .maxWith(REMOTE_FILE_COMPARATOR)
                assertEquals(3L, newest.revision)
            } finally {
                ahead.close()
                lagging.close()
                server.close()
            }
        }

    @Test
    fun observedLocalChangeOnLaggingDeviceDownloadsWithoutUploading() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val ahead = SyncTestContext(server.url)
            val lagging = SyncTestContext(server.url, autoUploadDelayMillis = 50)
            try {
                ahead.database.history.put(
                    HistoryItem("shared", "source", "Shared", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(ahead.sync.upload())
                assertIs<AppResult.Success<DataSyncOutcome>>(lagging.sync.download())
                ahead.database.history.put(
                    HistoryItem("newer", "source", "Newer", "cover", updatedAt = 2),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(ahead.sync.upload())

                lagging.sync.start(downloadOnStart = false)
                delay(100.milliseconds)
                lagging.database.history.put(
                    HistoryItem("stale", "source", "Stale", "cover", updatedAt = 3),
                )
                withTimeout(3_000.milliseconds) {
                    while (lagging.database.history
                            .allNow()
                            .none { item -> item.comicId == "newer" }
                    ) {
                        delay(10.milliseconds)
                    }
                }
                delay(200.milliseconds)

                assertEquals(2, server.putRequests)
                assertEquals(
                    setOf("shared", "newer"),
                    lagging.database.history
                        .allNow()
                        .map(HistoryItem::comicId)
                        .toSet(),
                )
                assertEquals(DataSyncPhase.Idle, lagging.sync.status.value.phase)
                assertNull(lagging.sync.status.value.lastError)
            } finally {
                ahead.close()
                lagging.close()
                server.close()
            }
        }

    @Test
    fun firstRevisionedUploadOutranksExistingTimestampFiles() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val local = SyncTestContext(server.url)
            try {
                server.files["9999999999999.venera"] = "{}".encodeToByteArray()
                assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.upload())
                val newest =
                    server.files.keys
                        .mapNotNull { SyncFileNames.parse(it) }
                        .maxWith(REMOTE_FILE_COMPARATOR)
                assertEquals(1L, newest.revision)
                assertFalse(assertIs<AppResult.Success<DataSyncOutcome>>(local.sync.download()).value.changed)
            } finally {
                local.close()
                server.close()
            }
        }

    @Test
    fun startupDownloadCanBeSuppressedAfterLocalRestore() =
        runBlocking {
            val server = InMemoryWebDavServer()
            val remote = SyncTestContext(server.url)
            val local = SyncTestContext(server.url)
            try {
                remote.database.history.put(
                    HistoryItem("remote", "source", "Remote", "cover", updatedAt = 1),
                )
                assertIs<AppResult.Success<DataSyncOutcome>>(remote.sync.upload())
                local.database.history.put(
                    HistoryItem("local", "source", "Local", "cover", updatedAt = 2),
                )

                local.sync.start(downloadOnStart = false)
                delay(150.milliseconds)

                assertEquals(
                    listOf("local"),
                    local.database.history
                        .allNow()
                        .map(HistoryItem::comicId),
                )
            } finally {
                remote.close()
                local.close()
                server.close()
            }
        }
}

private const val SYNC_SOURCE_KEY = "sync_source"
private val SOURCE_REPOSITORY_EXCLUSIONS =
    listOf("comicSourceListUrl", "comicSourceRepositories", "comicSourceRepositoriesMigrated")

private fun testBinding(repository: String): SourceBinding =
    SourceBinding(repository, "https://$repository.example/index.json", "https://$repository.example/source.js")

private suspend fun withSyncPeers(
    beforeLocalReload: suspend (Int) -> Unit = {},
    block: suspend (InMemoryWebDavServer, SyncTestContext, SyncTestContext) -> Unit,
) {
    val server = InMemoryWebDavServer()
    val remote = SyncTestContext(server.url)
    val local = SyncTestContext(server.url, beforeReload = beforeLocalReload)
    try {
        block(server, remote, local)
    } finally {
        remote.close()
        local.close()
        server.close()
    }
}

private suspend fun SyncTestContext.installSyncSource(
    key: String = SYNC_SOURCE_KEY,
    binding: String? = null,
    updateUrl: String? = null,
    version: String = "1.0.0",
) {
    assertIs<AppResult.Success<*>>(sources.installCode("$key.js", syncSource(key, version, updateUrl)))
    if (binding != null) database.sources.putData(key, SOURCE_BINDING_KEY, binding)
    sources.reload()
}

private fun SyncTestContext.binding(): String? = database.sources.getData(SYNC_SOURCE_KEY, SOURCE_BINDING_KEY)

private class SyncTestContext(
    webDavUrl: String,
    autoUploadDelayMillis: Long = 5_000,
    autoSyncEnabled: Boolean? = true,
    stageRestoreAction: suspend () -> AppResult<Unit> = { error("Not used") },
    includeCollectionAdapter: Boolean = false,
    beforeReload: suspend (Int) -> Unit = {},
) : AutoCloseable {
    private val fileSystem = FileSystem.SYSTEM
    private val root = Files.createTempDirectory("venera-sync-test").toFile().toOkioPath()
    private val platform = SyncTestPlatform(root)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(fileSystem, root)
    private val implicitData = ImplicitDataStore(fileSystem, root)
    val database = AppDatabase(platform.createDatabaseDriver())
    val cookies = DatabaseCookieStorage(database.database)
    private val network = NetworkClient(cookies, settings.settings.value)
    val sources =
        createComicSourceService(platform, fileSystem, network, database.sources, settings)
    val collectionRepository = ComicCollectionRepository(settings, scope)
    val synchronizedSources: ComicSourceService =
        if (includeCollectionAdapter) {
            CollectionComicSourceService(
                sources,
                collectionRepository,
                settings,
                database.localComics,
                LocalLibrary(fileSystem, platform.paths),
                fileSystem,
                scope,
            )
        } else {
            sources
        }
    private val backup =
        object : BackupService {
            override suspend fun exportBackup(): AppResult<ByteArray> = error("Not used")

            override suspend fun stageRestore(file: PickedFile): AppResult<Unit> = error("Not used")

            override suspend fun stageRestore(bytes: ByteArray): AppResult<Unit> = stageRestoreAction()

            override suspend fun importPicaData(file: PickedFile): AppResult<PicaImportResult> =
                error("Not used")

            override suspend fun uploadToWebDav(config: WebDavBackupConfig): AppResult<Unit> = error("Not used")

            override suspend fun downloadFromWebDav(config: WebDavBackupConfig): AppResult<Unit> = error("Not used")
        }
    val sync: DataSyncService

    init {
        runBlocking {
            settings.load()
            implicitData.load()
            settings.update { it.copy(webdav = listOf(webDavUrl, "", "")) }
            if (autoSyncEnabled != null) {
                implicitData.put(WEB_DAV_AUTO_SYNC_KEY, JsonPrimitive(autoSyncEnabled))
            }
            sources.initialize()
        }
        sync =
            DataSyncService(
                fileSystem,
                platform.paths,
                database,
                cookies,
                settings,
                implicitData,
                object : ComicSourceService by synchronizedSources {
                    private var reloads = 0

                    override suspend fun reload() {
                        beforeReload(++reloads)
                        this@SyncTestContext.synchronizedSources.reload()
                    }
                },
                network,
                backup,
                scope,
                autoUploadDelayMillis,
            )
    }

    override fun close() {
        scope.cancel()
        synchronizedSources.close()
        network.close()
        cookies.close()
        database.close()
        fileSystem.deleteRecursively(root)
    }
}

private fun syncSource(key: String, version: String = "1.0.0", updateUrl: String? = null): String =
    """
    class SyncSource extends ComicSource {
        name = "$key"
        key = "$key"
        version = "$version"
        ${updateUrl?.let { "url = \"$it\"" }.orEmpty()}

        init = () => this.saveData("initialized", this.loadData("value"))
    }
    """.trimIndent()

private class InMemoryWebDavServer(
    initialDirectoryExists: Boolean = true,
    private val directoryCreationStatus: Int = 201,
) : AutoCloseable {
    @Volatile
    var directoryExists = initialDirectoryExists
        private set

    val files = ConcurrentHashMap<String, ByteArray>()
    val getRequests = ConcurrentHashMap<String, Int>()
    private val mutablePutRequests =
        java.util.concurrent.atomic
            .AtomicInteger()
    val putRequests: Int get() = mutablePutRequests.get()

    @Volatile
    var chunkDirectoryExists = false
        private set

    /** Stored chunks by file name, with the epoch millis they were written at. */
    val chunks = ConcurrentHashMap<String, ByteArray>()
    val chunkModified = ConcurrentHashMap<String, Long>()
    val chunkPuts =
        java.util.concurrent.atomic
            .AtomicInteger()
    val chunkGets =
        java.util.concurrent.atomic
            .AtomicInteger()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val url: String

    init {
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            if (path.startsWith(CHUNK_PATH)) {
                handleChunk(exchange, path.removePrefix(CHUNK_PATH))
                return@createContext
            }
            // Source-update fixtures share this server but are outside the sync collection.
            val sourceFileRequest =
                exchange.requestMethod == "GET" &&
                    path in setOf("/sync/index.json", "/sync/pinned.js", "/sync/fallback.js")
            if (!path.startsWith("/sync/venera/") && !sourceFileRequest) {
                exchange.respond(404)
                return@createContext
            }
            if (!sourceFileRequest &&
                (
                    path.removePrefix("/sync/venera/").contains('/') ||
                        (!directoryExists && exchange.requestMethod != "MKCOL")
                )
            ) {
                exchange.respond(404)
                return@createContext
            }
            val name =
                exchange.requestURI.path
                    .trim('/')
                    .substringAfterLast('/', "")
            when (exchange.requestMethod) {
                "MKCOL" -> {
                    if (directoryExists) {
                        exchange.respond(405)
                    } else {
                        if (directoryCreationStatus in 200..299) directoryExists = true
                        exchange.respond(directoryCreationStatus)
                    }
                }

                "PROPFIND" -> {
                    val entries =
                        files.keys.joinToString("") { fileName ->
                            "<d:response><d:href>/sync/venera/$fileName</d:href>" +
                                "<d:propstat><d:prop><d:getcontentlength>" +
                                "${files[fileName]?.size ?: 0}</d:getcontentlength>" +
                                "<d:getetag>\"${files[fileName]?.contentHashCode()}\"</d:getetag>" +
                                "</d:prop></d:propstat></d:response>"
                        }
                    exchange.respond(
                        207,
                        "<?xml version=\"1.0\"?><d:multistatus xmlns:d=\"DAV:\">$entries</d:multistatus>"
                            .encodeToByteArray(),
                    )
                }

                "PUT" -> {
                    mutablePutRequests.incrementAndGet()
                    files[name] = exchange.requestBody.readAllBytes()
                    exchange.respond(201)
                }

                "GET" -> {
                    getRequests.merge(name, 1, Int::plus)
                    val body = files[name]
                    if (body == null) exchange.respond(404) else exchange.respond(200, body)
                }

                "DELETE" -> {
                    files.remove(name)
                    exchange.respond(204)
                }

                else -> {
                    exchange.respond(405)
                }
            }
        }
        server.start()
        url = "http://127.0.0.1:${server.address.port}/sync/"
    }

    private fun handleChunk(
        exchange: com.sun.net.httpserver.HttpExchange,
        name: String,
    ) {
        if (!directoryExists) {
            exchange.respond(404)
            return
        }
        if (name.isEmpty()) {
            when (exchange.requestMethod) {
                "MKCOL" -> {
                    if (chunkDirectoryExists) {
                        exchange.respond(405)
                    } else {
                        chunkDirectoryExists = true
                        exchange.respond(201)
                    }
                }

                "PROPFIND" -> {
                    if (!chunkDirectoryExists) {
                        exchange.respond(404)
                        return
                    }
                    val entries =
                        chunks.keys.joinToString("") { fileName ->
                            val modified =
                                java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(
                                    java.time.Instant
                                        .ofEpochMilli(chunkModified.getValue(fileName))
                                        .atZone(java.time.ZoneOffset.UTC),
                                )
                            "<d:response><d:href>$CHUNK_PATH$fileName</d:href><d:propstat><d:prop>" +
                                "<d:getlastmodified>$modified</d:getlastmodified></d:prop></d:propstat></d:response>"
                        }
                    exchange.respond(
                        207,
                        "<?xml version=\"1.0\"?><d:multistatus xmlns:d=\"DAV:\">$entries</d:multistatus>"
                            .encodeToByteArray(),
                    )
                }

                else -> {
                    exchange.respond(405)
                }
            }
            return
        }
        if (!chunkDirectoryExists || name.contains('/')) {
            // Like real servers: a missing parent collection is a conflict for PUT.
            exchange.respond(if (exchange.requestMethod == "PUT") 409 else 404)
            return
        }
        when (exchange.requestMethod) {
            "PUT" -> {
                chunkPuts.incrementAndGet()
                chunks[name] = exchange.requestBody.readAllBytes()
                chunkModified[name] = System.currentTimeMillis()
                exchange.respond(201)
            }

            "GET" -> {
                chunkGets.incrementAndGet()
                val body = chunks[name]
                if (body == null) exchange.respond(404) else exchange.respond(200, body)
            }

            "DELETE" -> {
                chunks.remove(name)
                chunkModified.remove(name)
                exchange.respond(204)
            }

            else -> {
                exchange.respond(405)
            }
        }
    }

    override fun close() {
        server.stop(0)
    }

    fun unreferencedChunks(): Set<String> {
        val referenced =
            files
                .filterKeys { name -> SyncFileNames.parse(name)?.isManifest == true }
                .values
                .flatMap { body -> SyncChunks.decodeManifest(body).chunkHashes }
                .map(SyncChunks::fileName)
                .toSet()
        return chunks.keys - referenced
    }

    /** Makes every stored chunk look [millis] older. */
    fun ageChunks(millis: Long) {
        chunkModified.replaceAll { _, modified -> modified - millis }
    }

    fun renameOnlyFile(name: String) {
        val entry = files.entries.single()
        // A `.venera` name holds a whole snapshot, as builds before chunked sync wrote it.
        val body =
            if (SyncFileNames.parse(entry.key)?.isManifest == true && !name.endsWith(".json")) {
                snapshot(entry.key).toString().encodeToByteArray()
            } else {
                entry.value
            }
        files.clear()
        files[name] = body
    }

    fun copyOnlyFileToNewerRevision() {
        val entry = files.entries.single()
        val file = assertNotNull(SyncFileNames.parse(entry.key))
        files[SyncFileNames.format(assertNotNull(file.revision) + 1, file.timestamp + 1, "other")] = entry.value
    }

    // Source-update fixtures share [files]; only revision names are snapshots.
    private fun onlyRevisionName(): String = files.keys.single { name -> SyncFileNames.parse(name) != null }

    fun onlySnapshot(): JsonObject = snapshot(onlyRevisionName())

    /** The newest uploaded snapshot, rebuilt from its manifest and chunks. */
    fun latestSnapshot(): JsonObject =
        snapshot(
            files.keys
                .mapNotNull { SyncFileNames.parse(it) }
                .maxWith(REMOTE_FILE_COMPARATOR)
                .name,
        )

    fun replaceOnlySnapshot(transform: (JsonObject) -> JsonObject) {
        val fileName = onlyRevisionName()
        val replacement = transform(onlySnapshot())
        if (SyncFileNames.parse(fileName)?.isManifest != true) {
            files[fileName] = replacement.toString().encodeToByteArray()
            return
        }
        val split = SyncChunks.split(replacement)
        split.chunks.forEach { (hash, json) ->
            chunks[SyncChunks.fileName(hash)] = SyncChunks.compress(json)
            chunkModified[SyncChunks.fileName(hash)] = System.currentTimeMillis()
        }
        files[fileName] = SyncChunks.encodeManifest(split.manifest)
    }

    private fun snapshot(fileName: String): JsonObject {
        val body = files.getValue(fileName)
        if (SyncFileNames.parse(fileName)?.isManifest != true) {
            return AppJson.parseToJsonElement(body.decodeToString()).jsonObject
        }
        return SyncChunks.assemble(SyncChunks.decodeManifest(body)) { hash ->
            AppJson.parseToJsonElement(SyncChunks.decompress(hash, chunks.getValue(SyncChunks.fileName(hash))))
        }
    }

    private companion object {
        const val CHUNK_PATH = "/sync/venera/$SYNC_CHUNK_DIRECTORY/"
    }
}

private fun com.sun.net.httpserver.HttpExchange.respond(
    status: Int,
    body: ByteArray = ByteArray(0),
) {
    sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
    if (body.isNotEmpty()) responseBody.use { output -> output.write(body) }
    close()
}

private class SyncTestPlatform(
    root: Path,
) : PlatformServices {
    override val platform = AppPlatform.Windows
    override val paths = AppPaths(root, root / "cache")
    override val databasePath = root / "venera.db"
    override val versionName = "test"
    override val systemLocale = "en_US"
    override val incomingLinks = emptyFlow<String>()
    override val volumeKeyEvents = emptyFlow<com.lings.venera.platform.VolumeKeyEvent>()

    override fun createDatabaseDriver(): SqlDriver =
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)

    override suspend fun pickFiles(filters: List<FilePickerFilter>, allowMultiple: Boolean) = emptyList<PickedFile>()

    override suspend fun pickDirectory(): Path? = null

    override suspend fun saveFile(suggestedName: String, bytes: ByteArray, filter: FilePickerFilter?): String? = null

    override suspend fun readClipboardText(): String? = null

    override suspend fun writeClipboardText(text: String) = Unit

    override fun openUrl(url: String) = true

    override fun shareText(text: String) = true

    override fun shareFile(path: Path, mimeType: String?) = true

    override suspend fun authenticate(reason: String) = AuthenticationResult.Unavailable

    override fun setKeepScreenOn(enabled: Boolean) = Unit

    override fun setVolumeKeyHandlingEnabled(enabled: Boolean) = Unit

    override fun close() = Unit
}
