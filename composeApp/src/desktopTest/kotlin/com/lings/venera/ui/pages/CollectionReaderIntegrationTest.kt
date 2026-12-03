package com.lings.venera.ui.pages

import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CachedMemberChapter
import com.lings.venera.model.CollectionMemberSnapshot
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.model.collectionChapterId
import com.lings.venera.model.newCollectionMember
import com.lings.venera.ui.AppRoute
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okio.ByteString.Companion.decodeBase64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CollectionReaderIntegrationTest {
    @Test
    fun deletedSavedTokenHasExplicitPickerAndDoesNotMarkFavoriteOrRewriteHistory() =
        runBlocking {
            withSourceFixture { container ->
                val removed = cachedMember("Removed work", "removed")
                val remaining = cachedMember("Remaining work", "remaining")
                val collection =
                    (
                        container.collectionRepository.create(
                            "Continuous collection",
                            listOf(removed, remaining),
                        ) as AppResult.Success
                    ).value
                val details =
                    assertIs<AppResult.Success<ComicDetails>>(
                        container.sourceService.loadDetails(COLLECTION_SOURCE_KEY, collection.id),
                    ).value
                val oldToken = collectionChapterId(removed, "chapter")
                val history =
                    HistoryItem(
                        collection.id,
                        COLLECTION_SOURCE_KEY,
                        collection.name,
                        "",
                        updatedAt = 9,
                        chapterId = oldToken,
                        chapterIndex = 0,
                        pageIndex = 7,
                    )
                container.database.history.put(history)
                container.database.favorites.createFolder("Collection tests")
                container.database.favorites.add(
                    FavoriteItem(
                        "Collection tests",
                        collection.id,
                        COLLECTION_SOURCE_KEY,
                        collection.name,
                        "",
                        createdAt = 1,
                        displayOrder = 0,
                        hasNewUpdate = true,
                    ),
                )
                assertIs<AppResult.Success<*>>(
                    container.collectionRepository.update(
                        collection.id,
                        collection.name,
                        listOf(remaining),
                        collection.revision,
                    ),
                )
                val routes = mutableListOf<AppRoute>()
                var backs = 0
                withSourceScene(container, width = 320, scale = 1.6f, content = {
                    ReaderPage(container, AppRoute.Reader(details, oldToken, initialPage = 7), { backs++ }, routes::add)
                }) { scene ->
                    scene.await { scene.hasText("Choose another chapter") }
                    val missingChapterMessage =
                        "This chapter left the collection. Choose another."
                    assertTrue(scene.hasText(missingChapterMessage))
                    assertEquals(history, container.database.history.get(collection.id, COLLECTION_SOURCE_KEY))
                    assertTrue(
                        container.database.favorites
                            .allNow("Collection tests")
                            .single()
                            .hasNewUpdate,
                    )
                    scene.click("Choose another chapter")
                    scene.await { scene.hasText("Remaining work chapter") }
                    scene.click("Remaining work chapter")
                    scene.await { routes.isNotEmpty() }
                    val chosen = assertIs<AppRoute.Reader>(routes.single())
                    assertEquals(collectionChapterId(remaining, "chapter"), chosen.chapterId)
                    assertEquals(0, chosen.initialPage)
                    assertEquals(history, container.database.history.get(collection.id, COLLECTION_SOURCE_KEY))
                    scene.capture("collection-removed-token-picker")
                    scene.click("Back")
                    assertEquals(1, backs)
                }
            }
        }

    @Test
    fun openReaderRevokesLoadedLocalPagesWhenDefinitionIsDeleted() =
        runBlocking {
            withSourceFixture { container ->
                val local = addCollectionLocal(container, "local-one", "Local original")
                val member = newCollectionMember(ComicReference(local.key, local.title, ""))
                val otherLocal = addCollectionLocal(container, "local-two", "Second local original")
                val other = newCollectionMember(ComicReference(otherLocal.key, otherLocal.title, ""))
                val collection =
                    (
                        container.collectionRepository.create(
                            "Delete while reading",
                            listOf(member, other),
                        ) as AppResult.Success
                    ).value
                val details =
                    assertIs<AppResult.Success<ComicDetails>>(
                        container.sourceService.loadDetails(COLLECTION_SOURCE_KEY, collection.id),
                    ).value
                val chapter =
                    details.chapters!!
                        .all
                        .first()
                        .id
                withSourceScene(container, content = {
                    ReaderPage(container, AppRoute.Reader(details, chapter), {}, {})
                }) { scene ->
                    scene.await {
                        container.database.history
                            .get(collection.id, COLLECTION_SOURCE_KEY)
                            ?.maxPage == 1
                    }
                    val reordered =
                        assertIs<AppResult.Success<com.lings.venera.model.ComicCollection>>(
                            container.collectionRepository.update(
                                collection.id,
                                collection.name,
                                listOf(other, member),
                                collection.revision,
                            ),
                        ).value
                    scene.await {
                        container.database.history
                            .get(collection.id, COLLECTION_SOURCE_KEY)
                            ?.chapterIndex == 1
                    }
                    assertEquals(
                        chapter,
                        container.database.history
                            .get(collection.id, COLLECTION_SOURCE_KEY)
                            ?.chapterId,
                    )
                    val before = container.database.history.get(collection.id, COLLECTION_SOURCE_KEY)
                    assertIs<AppResult.Success<Unit>>(
                        container.collectionRepository.delete(collection.id, reordered.revision),
                    )
                    scene.await { scene.hasText("Collection was deleted or is unavailable") }
                    assertTrue(scene.hasText("Back"))
                    assertEquals(before, container.database.history.get(collection.id, COLLECTION_SOURCE_KEY))
                    assertTrue(container.localLibrary.pages(local).isNotEmpty())
                    assertTrue(
                        container.database.history
                            .allNow()
                            .none { it.key == local.key },
                    )
                    scene.capture("collection-deleted-open-reader")
                }
            }
        }

    @Test
    fun detailDownloadSelectionExplainsFanoutAndReportsLocalAndMissingMembers() =
        runBlocking {
            withSourceFixture { container ->
                val local = addCollectionLocal(container, "download-local", "Downloaded original")
                val downloaded = newCollectionMember(ComicReference(local.key, local.title, ""))
                val unavailable = cachedMember("Missing original", "missing")
                val collection =
                    (
                        container.collectionRepository.create(
                            "Partial downloads",
                            listOf(downloaded, unavailable),
                        ) as AppResult.Success
                    ).value
                withSourceScene(container, content = {
                    ComicDetailsPage(container, collection.toCollectionComic(), {}, {})
                }) { scene ->
                    scene.await { scene.hasText("Download") }
                    scene.click("Download")
                    scene.click("Select All", icon = true)
                    scene.click("Download Selected", icon = true)
                    scene.await { scene.hasText("Download original works") }
                    val downloadExplanation =
                        "Downloads go under each original work; downloaded chapters are reused."
                    assertTrue(scene.hasText(downloadExplanation))
                    assertTrue(
                        container.database.downloads
                            .allNow()
                            .isEmpty(),
                    )
                    scene.click("Download")
                    scene.await { scene.hasText("Queued: 0 · Already on device: 1 · Failed: 1") }
                    assertTrue(scene.hasTextContaining("Downloaded original"))
                    assertTrue(scene.hasTextContaining("Missing original"))
                    assertTrue(
                        container.database.downloads
                            .allNow()
                            .isEmpty(),
                    )
                    scene.capture("collection-download-partial-result")
                }
            }
        }

    @Test
    fun memberOriginalJumpUsesOriginalLocalIdentity() =
        runBlocking {
            withSourceFixture { container ->
                val local = addCollectionLocal(container, "jump-local", "Original local destination")
                val member = newCollectionMember(ComicReference(local.key, local.title, ""))
                val collection =
                    (
                        container.collectionRepository.create(
                            "Original jump",
                            listOf(member),
                        ) as AppResult.Success
                    ).value
                val routes = mutableListOf<AppRoute>()
                withSourceScene(container, content = {
                    CollectionMembersSection(container, collection, emptyList(), routes::add)
                }) { scene ->
                    scene.await { scene.hasText("Open original work") }
                    scene.click("Open original work")
                    assertEquals(listOf<AppRoute>(AppRoute.LocalDetails(local)), routes)
                }
            }
        }

    @Test
    fun originalLocalDetailsAddsOriginalIdentityOnlyAfterConfirmation() =
        runBlocking {
            withSourceFixture { container ->
                val local = addCollectionLocal(container, "add-from-detail", "Local work to add")
                val collection =
                    (
                        container.collectionRepository.create(
                            "Destination collection",
                        ) as AppResult.Success
                    ).value
                val history = HistoryItem(local.comicId, local.sourceKey, local.title, "", updatedAt = 4, pageIndex = 2)
                container.database.history.put(history)
                withSourceScene(container, content = {
                    LocalDetailsPage(container, local, {}, {}, openReader = { _, _ -> })
                }) { scene ->
                    scene.await { scene.hasText("Local work to add") }
                    scene.click("More", icon = true)
                    scene.await { scene.hasText("Add to collection") }
                    scene.click("Add to collection")
                    scene.await { scene.hasText("Destination collection") }
                    scene.click("Destination collection")
                    assertTrue(
                        container.collectionRepository
                            .find(collection.id)!!
                            .members
                            .isEmpty(),
                    )
                    scene.click("Cancel")
                    assertTrue(
                        container.collectionRepository
                            .find(collection.id)!!
                            .members
                            .isEmpty(),
                    )
                    scene.click("Destination collection")
                    scene.click("Add to collection")
                    scene.await {
                        container.collectionRepository
                            .find(collection.id)!!
                            .members.size == 1
                    }
                    val added =
                        container.collectionRepository
                            .find(collection.id)!!
                            .members
                            .single()
                    assertEquals(local.key, added.reference.key)
                    assertEquals("", added.reference.cover)
                    assertEquals(history, container.database.history.get(local.comicId, local.sourceKey))
                }
            }
        }

    @Test
    fun builtInCollectionIsAbsentFromScriptSourceManagement() =
        runBlocking {
            withSourceFixture { container ->
                assertIs<AppResult.Success<*>>(container.collectionRepository.create("Native collection"))
                val builtIn =
                    container.sourceService.sources.value
                        .single { it.isBuiltIn }
                withSourceScene(container, content = { SourcesPage(container, {}, {}) }) { scene ->
                    scene.await { scene.hasText("星河漫画") }
                    assertFalse(scene.hasText(builtIn.name))
                    assertTrue(
                        container.sourceService.sources.value
                            .any { it.isBuiltIn },
                    )
                }
            }
        }

    private fun cachedMember(title: String, id: String) =
        newCollectionMember(ComicReference(ComicKey(id, "source-not-installed"), title, "")).copy(
            snapshot =
                CollectionMemberSnapshot(
                    title,
                    "",
                    chapters = listOf(CachedMemberChapter("chapter", "$title chapter")),
                ),
        )
}

internal fun addCollectionLocal(container: AppContainer, id: String, title: String): LocalComic {
    val local = LocalComic(id, title, "", emptyList(), id, JsonObject(emptyMap()), "cover.png", 0, emptyList(), 1)
    val directory = container.localLibrary.comicDirectory(local)
    container.fileSystem.createDirectories(directory)
    val image =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lE" +
            "QVR42mP8/x8AAwMCAO+a5c8AAAAASUVORK5CYII="
    container.fileSystem.write(directory / "1.png") {
        write(requireNotNull(image.decodeBase64()))
    }
    container.database.localComics.put(local)
    return local
}
