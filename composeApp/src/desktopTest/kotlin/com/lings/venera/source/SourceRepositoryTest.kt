package com.lings.venera.source

import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class SourceRepositoryTest {
    @Test
    fun canonicalUrlsNormalizeOnlyEquivalentComponents() {
        assertEquals(
            "https://example.com/Repo/index.json?Branch=Main",
            canonicalSourceUrl(" HTTPS://EXAMPLE.COM:443/Repo/index.json?Branch=Main "),
        )
        assertEquals("http://example.com/", canonicalSourceUrl("http://EXAMPLE.COM:80"))
        assertEquals(
            "https://example.com/repo/index.json",
            canonicalSourceUrl("https://example.com/repo/dir/../index.json"),
        )
        assertEquals("https://example.com/a%2Fb?q=A%2FB", canonicalSourceUrl("https://example.com/a%2Fb?q=A%2FB"))
        assertNotEquals(
            canonicalSourceUrl("https://example.com/Repo/"),
            canonicalSourceUrl("https://example.com/repo/"),
        )
        assertNotEquals(canonicalSourceUrl("https://example.com/repo"), canonicalSourceUrl("https://example.com/repo/"))
        assertNotEquals(canonicalSourceUrl("https://example.com/?q=A"), canonicalSourceUrl("https://example.com/?q=a"))
    }

    @Test
    fun credentialsFragmentsAndNonHttpUrlsAreRejected() {
        listOf(
            "https://user:pass@example.com/index.json",
            "https://user@example.com/a",
            "https://example.com/a#b",
            "file:///tmp/index.json",
            "javascript:alert(1)",
            "//example.com/a",
            "https:///index.json",
            "https://example.com:0/a",
            "https://example.com:99999/a",
        ).forEach {
            assertNull(canonicalSourceUrl(it), it)
        }
    }

    @Test
    fun resolverSupportsRelativeUrlsAndRejectsInvalidExplicitUrlRatherThanFallingBack() {
        val entry = SourceIndexEntry("Source", "source", "1", fileName = "fallback.js", url = "../scripts/source.js")
        assertEquals(
            "https://example.com/scripts/source.js",
            resolveSourceDownloadUrl("https://example.com/repo/index.json", entry),
        )
        assertNull(
            resolveSourceDownloadUrl(
                "https://example.com/index.json",
                entry.copy(url = "https://user@example.com/source.js"),
            ),
        )
        assertNull(resolveSourceDownloadUrl("https://example.com/index.json", entry.copy(url = "file:///source.js")))
        assertEquals(
            "https://example.com/fallback.js",
            resolveSourceDownloadUrl("https://example.com/index.json", entry.copy(url = "")),
        )
    }

    @Test
    fun malformedBindingCannotBecomeUnbound() {
        assertEquals(SourceBindingState.Unbound, parseSourceBinding(null))
        val binding = SourceBinding("repo", "https://example.com/index.json", "https://example.com/source.js")
        assertEquals(SourceBindingState.Bound(binding), parseSourceBinding(binding.encoded()))
        listOf(
            "",
            "null",
            "{}",
            "[]",
            "{broken",
            binding.copy(formatVersion = 2).encoded(),
            binding.copy(repositoryId = "").encoded(),
            binding.copy(scriptUrl = "https://user@example.com/a.js").encoded(),
            binding.copy(indexUrl = "HTTPS://EXAMPLE.COM/index.json").encoded(),
        ).forEach {
            assertEquals(SourceBindingState.Invalid, parseSourceBinding(it), it)
        }
    }

    @Test
    fun candidateIdentityIncludesRepositoryAndExactScript() {
        val a = SourceRepository("a", "A", "https://a.test/index.json")
        val b = SourceRepository("b", "B", "https://b.test/index.json")
        val entry = SourceIndexEntry("Same", "same", "1")
        val first = SourceCatalogEntry(a, entry, "https://a.test/one.js")
        assertNotEquals(first.id, first.copy(repository = b).id)
        assertNotEquals(first.id, first.copy(scriptUrl = "https://a.test/two.js").id)
    }

    @Test
    fun migrationRetainsExplicitUrlAndNeverResurrectsAnEmptyMigratedList() =
        runBlocking {
            val root = Files.createTempDirectory("venera-repository-migration").toFile().toOkioPath()
            try {
                val settings = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                settings.update { it.copy(comicSourceListUrl = "https://Old.Example/repo/index.json") }
                settings.migrateSourceRepositories()
                assertEquals(
                    "https://old.example/repo/index.json",
                    settings.settings.value.comicSourceRepositories
                        .single()
                        .url,
                )
                settings.update { it.copy(comicSourceRepositories = emptyList()) }
                settings.migrateSourceRepositories()
                val restarted = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                restarted.migrateSourceRepositories()
                assertEquals(emptyList(), restarted.settings.value.comicSourceRepositories)
                assertEquals(true, restarted.settings.value.comicSourceRepositoriesMigrated)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun migrationPreservesAlreadyConfiguredRepositories() =
        runBlocking {
            val root = Files.createTempDirectory("venera-repository-existing").toFile().toOkioPath()
            try {
                val settings = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val repository = SourceRepository("custom", "Custom", "https://custom.example/index.json", false)
                settings.update { it.copy(comicSourceRepositories = listOf(repository)) }
                settings.migrateSourceRepositories()
                assertEquals(listOf(repository), settings.settings.value.comicSourceRepositories)
                assertEquals(SourceBindingState.Unbound, parseSourceBinding(null))
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
