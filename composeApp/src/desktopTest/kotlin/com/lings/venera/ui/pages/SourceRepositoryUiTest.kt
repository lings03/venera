package com.lings.venera.ui.pages

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.source.RepositoryCatalog
import com.lings.venera.source.SourceBinding
import com.lings.venera.source.SourceBindingState
import com.lings.venera.source.SourceCatalogEntry
import com.lings.venera.source.SourceRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SourceRepositoryUiTest {
    @Test
    fun equivalentRepositoryAddressStillMatchesPinnedOrigin() {
        val repository = SourceRepository("fixture", "Repository", "https://EXAMPLE.org:443/index.json")
        val entry = SourceIndexEntry("Fixture", "source_fixture", "1.3.0", url = "https://example.org/source.js")
        val candidate = SourceCatalogEntry(repository, entry, "https://example.org/source.js")
        val binding =
            SourceBindingState.Bound(
                SourceBinding(repository.id, "https://example.org/index.json", candidate.scriptUrl),
            )
        assertTrue(sourceCandidateIsBound(candidate, binding))
        assertFalse(
            sourceCandidateIsBound(
                candidate.copy(repository = repository.copy(url = "https://example.org/Index.json")),
                binding,
            ),
        )
        assertFalse(
            sourceCandidateIsBound(
                candidate.copy(repository = repository.copy(url = "https://example.org/index.json?branch=next")),
                binding,
            ),
        )
    }

    @Test
    fun catalogKeepsSameKeyCandidatesAcrossRepositoriesAndScriptUrls() =
        runBlocking {
            withRepositoryFixture { container, _, _ ->
                withSourceScene(container, content = { SourcesPage(container, {}, {}, initialTab = 1) }) { scene ->
                    scene.await { scene.hasText("Available · 3") }
                    scene.input("Repository A")
                    scene.await { scene.hasTextContaining("/first.js") }
                    scene.scrollTo(repositoryScript(container, "second.js"))
                    assertTrue(scene.hasText(repositoryScript(container, "second.js")))
                    scene.input("Repository B")
                    scene.await { scene.hasText(repositoryScript(container, "third.js")) }
                    assertTrue(scene.hasText("Bind source"))
                    assertFalse(
                        scene.hasText("Install"),
                        "Installed keys must offer explicit binding, never overwrite installation",
                    )
                    assertEquals(1, container.sourceService.sources.value.size)
                    assertEquals(
                        "1.2.0",
                        container.sourceService.sources.value
                            .single()
                            .version,
                    )
                    scene.capture("source-repository-duplicate-candidates")
                }
            }
        }

    @Test
    fun selectingAnOriginDoesNotBindUntilConfirmedAndCancelLeavesCodeUnchanged() =
        runBlocking {
            withRepositoryFixture { container, repository, _ ->
                val show = mutableStateOf(true)
                val original =
                    assertIs<AppResult.Success<String>>(
                        container.sourceService.sourceCode("source_fixture"),
                    ).value
                withSourceScene(container, content = {
                    if (show.value) {
                        SourceBindingDialog(
                            container,
                            "source_fixture",
                            "星河漫画",
                            onDismissRequest = { show.value = false },
                        )
                    }
                }) { scene ->
                    scene.await { scene.hasText("Repository A") }
                    scene.click("Repository A")
                    scene.await { scene.hasText("Bind 星河漫画?") }
                    assertFalse(
                        container.sourceService.sourceBindings.value["source_fixture"] is SourceBindingState.Bound,
                    )
                    assertTrue(scene.hasText(repository.url))
                    scene.capture("source-binding-confirmation")
                    scene.click("Cancel")
                    scene.await { !scene.hasText("Bind 星河漫画?") }
                    assertFalse(
                        container.sourceService.sourceBindings.value["source_fixture"] is SourceBindingState.Bound,
                    )
                    show.value = true
                    scene.await { scene.hasText("Repository A") }
                    scene.click("Repository A")
                    scene.await { scene.hasText("Bind 星河漫画?") }
                    scene.click("Bind source")
                    scene.await { !show.value }
                    val bound =
                        assertIs<SourceBindingState.Bound>(
                            container.sourceService.sourceBindings.value["source_fixture"],
                        )
                    assertEquals(repository.id, bound.binding.repositoryId)
                    assertEquals(repository.url, bound.binding.indexUrl)
                    assertEquals(
                        original,
                        assertIs<AppResult.Success<String>>(container.sourceService.sourceCode("source_fixture")).value,
                    )
                }
            }
        }

    @Test
    fun disablingAReviewedOriginDisablesConfirmationWithoutRemapping() =
        runBlocking {
            withRepositoryFixture { container, repository, _ ->
                val candidate =
                    container.sourceService.repositoryCatalogs.value
                        .single {
                            it.repository.id ==
                                repository.id
                        }.entries
                        .first()
                withSourceScene(container, content = {
                    SourceBindingDialog(container, "source_fixture", "星河漫画", candidate, {})
                }) { scene ->
                    scene.await { scene.hasText("Bind 星河漫画?") }
                    assertIs<AppResult.Success<Unit>>(
                        container.sourceService.setRepositoryEnabled(repository.id, false),
                    )
                    scene.await { scene.hasTextContaining("This origin changed") }
                    assertTrue(scene.action("Bind source").config.contains(SemanticsProperties.Disabled))
                    assertFalse(
                        container.sourceService.sourceBindings.value["source_fixture"] is SourceBindingState.Bound,
                    )
                }
            }
        }

    @Test
    fun repositoryUrlEditRequiresSeparateConfirmationAndCanBeCancelled() =
        runBlocking {
            withSourceFixture { container ->
                val original = SourceRepository("fixture", "Repository", "https://example.org/old.json")
                var saves = 0
                val dismissed = mutableStateOf(false)
                withSourceScene(container, content = {
                    if (!dismissed.value) {
                        SourceRepositoryEditorDialog(
                            original,
                            onDismissRequest = { dismissed.value = true },
                            onSave = { name, url ->
                                saves++
                                AppResult.Success(original.copy(name = name, url = url))
                            },
                        )
                    }
                }) { scene ->
                    scene.await { scene.hasInput() }
                    scene.input("https://example.org/new.json", fieldIndex = 1)
                    scene.click("Save")
                    scene.await { scene.hasText("Change repository URL?") }
                    assertEquals(0, saves)
                    assertTrue(scene.hasTextContaining("keep the old URL"))
                    scene.click("Cancel")
                    assertTrue(dismissed.value)
                    assertEquals(0, saves)
                }
            }
        }

    @Test
    fun failedUrlChangeReturnsToTheExistingDraftForCorrection() =
        runBlocking {
            withSourceFixture { container ->
                val original = SourceRepository("fixture", "Repository", "https://example.org/old.json")
                val saved = mutableListOf<Pair<String, String>>()
                withSourceScene(container, content = {
                    SourceRepositoryEditorDialog(
                        original,
                        onDismissRequest = {},
                        onSave = { name, url ->
                            saved += name to url
                            AppResult.Failure("Please correct this address")
                        },
                    )
                }) { scene ->
                    scene.await { scene.hasInput() }
                    scene.input("Edited repository", fieldIndex = 0)
                    scene.input("https://example.org/new.json", fieldIndex = 1)
                    scene.click("Save")
                    scene.await { scene.hasText("Change repository URL?") }
                    scene.click("Save")
                    scene.await { scene.hasInput() && scene.hasText("Please correct this address") }
                    assertEquals(listOf("Edited repository" to "https://example.org/new.json"), saved)
                    scene.capture("source-repository-url-draft-error")
                    scene.input("https://example.org/fixed.json", fieldIndex = 1)
                    scene.click("Save")
                    scene.await { scene.hasText("Change repository URL?") }
                    scene.click("Save")
                    scene.await { saved.size == 2 }
                    assertEquals("Edited repository" to "https://example.org/fixed.json", saved.last())
                }
            }
        }

    @Test
    fun missingPinnedScriptIsShownWithoutPickingAnotherSameKeyCandidate() =
        runBlocking {
            withSourceFixture { container ->
                val repository = SourceRepository("fixture", "Repository", "https://example.org/index.json")
                val entry = SourceIndexEntry("Fixture", "source_fixture", "1.3.0", url = "https://example.org/first.js")
                val candidate = SourceCatalogEntry(repository, entry, "https://example.org/first.js")
                val binding =
                    SourceBindingState.Bound(
                        SourceBinding(repository.id, repository.url, candidate.scriptUrl),
                    )
                val catalogs = mutableStateOf(listOf(RepositoryCatalog(repository, listOf(candidate), loaded = true)))
                withSourceScene(container, content = {
                    SourceBindingSummary("source_fixture", binding, catalogs.value)
                }) { scene ->
                    scene.await { scene.hasText("Pinned update origin") }
                    catalogs.value =
                        listOf(
                            RepositoryCatalog(
                                repository,
                                listOf(
                                    candidate.copy(
                                        entry = entry.copy(url = "https://example.org/second.js"),
                                        scriptUrl = "https://example.org/second.js",
                                    ),
                                ),
                                loaded = true,
                            ),
                        )
                    scene.await { scene.hasText("Pinned script missing from catalog · updates paused") }
                    assertFalse(scene.hasText("Pinned update origin"))
                    assertEquals("https://example.org/first.js", binding.binding.scriptUrl)
                }
            }
        }

    @Test
    fun removingRepositoryKeepsInstalledSourceAndItsOriginalPin() =
        runBlocking {
            withRepositoryFixture { container, repository, _ ->
                val candidate =
                    container.sourceService.repositoryCatalogs.value
                        .single {
                            it.repository.id ==
                                repository.id
                        }.entries
                        .first()
                assertIs<AppResult.Success<Unit>>(container.sourceService.bindSource("source_fixture", candidate))
                val originalBinding = container.sourceService.sourceBindings.value["source_fixture"]
                val originalCode =
                    assertIs<AppResult.Success<String>>(
                        container.sourceService.sourceCode("source_fixture"),
                    ).value
                withSourceScene(container, content = { SourcesPage(container, {}, {}, initialTab = 2) }) { scene ->
                    scene.await { scene.hasText("Repository A") }
                    scene.input("Repository A")
                    scene.click("Remove")
                    scene.await { scene.hasTextContaining("Installed sources and data stay") }
                    scene.click("Cancel")
                    assertTrue(
                        container.sourceService.repositoryCatalogs.value
                            .any { it.repository.id == repository.id },
                    )
                    scene.click("Remove")
                    scene.await { scene.hasText("Confirm") }
                    scene.click("Confirm")
                    scene.await {
                        container.sourceService.repositoryCatalogs.value.none {
                            it.repository.id ==
                                repository.id
                        }
                    }
                    assertEquals(originalBinding, container.sourceService.sourceBindings.value["source_fixture"])
                    assertEquals(
                        originalCode,
                        assertIs<AppResult.Success<String>>(container.sourceService.sourceCode("source_fixture")).value,
                    )
                    assertEquals(1, container.sourceService.sources.value.size)
                }
            }
        }

    @Test
    fun bindingConfirmationKeepsExactUrlsScrollableAtNarrowLargeText() =
        runBlocking {
            withRepositoryFixture { container, repository, _ ->
                val candidate =
                    container.sourceService.repositoryCatalogs.value
                        .single { it.repository.id == repository.id }
                        .entries
                        .first()
                val show = mutableStateOf(true)
                withSourceScene(container, width = 320, scale = 1.6f, content = {
                    if (show.value) {
                        SourceBindingDialog(
                            container,
                            "source_fixture",
                            "星河漫画",
                            candidate,
                            onDismissRequest = { show.value = false },
                        )
                    }
                }) { scene ->
                    scene.await { scene.hasText("Bind 星河漫画?") }
                    scene.revealText(repository.url)
                    scene.capture("source-binding-confirmation-320-index")
                    scene.revealText(candidate.scriptUrl)
                    scene.capture("source-binding-confirmation-320-script")
                    assertFalse(scene.action("Bind source").config.contains(SemanticsProperties.Disabled))
                    scene.click("Cancel")
                    scene.await { !show.value }
                    assertFalse(
                        container.sourceService.sourceBindings.value["source_fixture"] is SourceBindingState.Bound,
                    )
                }
            }
        }

    @Test
    fun duplicateAndBlankRepositoryIdsRenderErrorsWithoutCollidingOrAmbiguousActions() =
        runBlocking {
            withSourceFixture { container ->
                val baseUrl = container.settingsStore.settings.value.comicSourceListUrl
                val damaged =
                    listOf(
                        SourceRepository("duplicate", "Duplicate A", "$baseUrl?origin=a"),
                        SourceRepository("duplicate", "Duplicate B", "$baseUrl?origin=b"),
                        SourceRepository("", "Blank A", "$baseUrl?origin=c"),
                        SourceRepository("", "Blank B", "$baseUrl?origin=d"),
                    )
                container.settingsStore.update {
                    it.copy(comicSourceRepositories = damaged, comicSourceRepositoriesMigrated = true)
                }
                container.sourceService.refreshRepositories()
                val rows = sourceRepositoryRows(container.sourceService.repositoryCatalogs.value)
                assertEquals(damaged.size, rows.map { it.key }.distinct().size)
                val trickyId = RepositoryCatalog(SourceRepository("invalid:0", "Valid", "$baseUrl?origin=valid"))
                val collisionRows = sourceRepositoryRows(rows.map { it.catalog } + trickyId)
                assertEquals(collisionRows.size, collisionRows.map { it.key }.distinct().size)
                assertTrue(rows.all { !it.canEdit && !it.canRemove })
                val uniqueBlank = sourceRepositoryRows(listOf(RepositoryCatalog(damaged.last()))).single()
                assertFalse(uniqueBlank.canEdit)
                assertTrue(uniqueBlank.canRemove, "An unambiguous malformed row can still be explicitly removed")
                for (tab in listOf(2, 1)) {
                    withSourceScene(
                        container,
                        content = { SourcesPage(container, {}, {}, initialTab = tab) },
                    ) { scene ->
                        scene.await { scene.hasTextContaining("Invalid or duplicate source repository") }
                        for (repository in damaged) {
                            if (tab == 2) {
                                scene.input(repository.name)
                            } else {
                                scene.scrollTo("${repository.name} · Could not load the source catalog")
                            }
                            scene.await {
                                scene.hasTextContaining(repository.name) &&
                                    scene.hasTextContaining("Invalid or duplicate source repository")
                            }
                            if (tab == 2) {
                                assertTrue(scene.action("Edit").config.contains(SemanticsProperties.Disabled))
                                assertTrue(scene.action("Remove").config.contains(SemanticsProperties.Disabled))
                                val toggle = scene.action("Enable repository · ${repository.name}", icon = true)
                                assertTrue(toggle.config.contains(SemanticsProperties.Disabled))
                            }
                        }
                        scene.capture("source-repositories-invalid-$tab")
                    }
                }
                assertEquals(damaged, container.settingsStore.settings.value.comicSourceRepositories)
                assertEquals(
                    "1.2.0",
                    container.sourceService.sources.value
                        .single()
                        .version,
                )
            }
        }

    @Test
    fun repositoryManagementFitsNarrowLargeTextAndDesktop() =
        runBlocking {
            withRepositoryFixture { container, _, _ ->
                for ((width, scale) in listOf(320 to 1.6f, 1100 to 1f)) {
                    withSourceScene(
                        container,
                        width,
                        scale,
                        content = { SourcesPage(container, {}, {}, initialTab = 2) },
                    ) { scene ->
                        scene.await { scene.hasText("Repository A") }
                        // Scope repeated action labels to one repository instead of a partially clipped next row.
                        scene.input("Repository A")
                        scene.await { scene.hasText("Repository A") && !scene.hasText("Repository B") }
                        scene.capture("source-repositories-$width")
                        for (label in listOf("Edit", "Remove")) {
                            val action = scene.action(label)
                            val bounds = action.boundsInRoot
                            val diagnostic = "$label at $width dp/$scale scale: bounds=$bounds, size=${action.size}"
                            assertTrue(bounds.left >= 0 && bounds.right <= width, diagnostic)
                            assertTrue(bounds.height >= 48, diagnostic)
                        }
                        assertTrue(scene.action("Add repository", icon = true).boundsInRoot.right <= width)
                    }
                }
            }
        }
}

private fun repositoryScript(container: AppContainer, fileName: String): String =
    container.sourceService.repositoryCatalogs.value
        .flatMap {
            it.entries
        }.single { it.scriptUrl.endsWith(fileName) }
        .scriptUrl

private suspend fun withRepositoryFixture(block: suspend (AppContainer, SourceRepository, SourceRepository) -> Unit) {
    withSourceFixture { container ->
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        for ((path, scripts) in listOf(
            "/a/index.json" to listOf("first.js", "second.js"),
            "/b/index.json" to listOf("third.js"),
        )) {
            server.createContext(path) { exchange ->
                val body =
                    scripts
                        .joinToString(prefix = "[", postfix = "]") { script ->
                            """{"name":"Duplicate source","key":"source_fixture","version":"1.3.0","url":"$baseUrl/$script"}"""
                        }.toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()
        try {
            container.sourceService.repositoryCatalogs.value.forEach { catalog ->
                assertIs<AppResult.Success<Unit>>(container.sourceService.removeRepository(catalog.repository.id))
            }
            val first =
                assertIs<AppResult.Success<SourceRepository>>(
                    container.sourceService.saveRepository(name = "Repository A", url = "$baseUrl/a/index.json"),
                ).value
            val second =
                assertIs<AppResult.Success<SourceRepository>>(
                    container.sourceService.saveRepository(name = "Repository B", url = "$baseUrl/b/index.json"),
                ).value
            container.sourceService.refreshRepositories()
            block(container, first, second)
        } finally {
            server.stop(0)
        }
    }
}
