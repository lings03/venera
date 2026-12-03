package com.lings.venera.settings

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncExclusionsTest {
    @Test
    fun legacyRepositoryExclusionExpandsWithoutChangingStoredFields() {
        val legacy = "comicSourceListUrl,futureOption"
        val fields = setOf("comicSourceListUrl", "comicSourceRepositories", "comicSourceRepositoriesMigrated")
        assertEquals(setOf("comicSourceListUrl", "futureOption"), SyncExclusions.parse(legacy))
        assertTrue(SyncExclusions.excludedFields(legacy).containsAll(fields))
        assertEquals(3, SyncExclusions.selectedCount(legacy, SyncExclusionCategory.Browsing))
        val selected = SyncExclusions.setSelected(legacy, SyncExclusionCategory.Browsing, true)
        assertTrue(SyncExclusions.isSelected(selected, SyncExclusionCategory.Browsing))
        val cleared = SyncExclusions.setSelected(selected, SyncExclusionCategory.Browsing, false)
        assertTrue(fields.none { it in SyncExclusions.excludedFields(cleared) })
        assertEquals(setOf("futureOption"), SyncExclusions.parse(cleared))
    }

    @Test
    fun categoryEditsPreserveUnknownAndOtherLegacyFields() {
        val original = " futureOption , readerMode,customFuture,readerMode, "
        val selected = SyncExclusions.setSelected(original, SyncExclusionCategory.Appearance, true)
        assertTrue(SyncExclusions.isSelected(selected, SyncExclusionCategory.Appearance))
        assertEquals(1, SyncExclusions.selectedCount(selected, SyncExclusionCategory.Reading))
        val removed = SyncExclusions.setSelected(selected, SyncExclusionCategory.Appearance, false)
        assertEquals(setOf("futureOption", "readerMode", "customFuture"), SyncExclusions.parse(removed))
        assertEquals(removed, SyncExclusions.setSelected(removed, SyncExclusionCategory.Appearance, false))
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun everyCategoryUsesKnownSerializedFieldsAndNoFieldBelongsToTwoCategories() {
        val descriptor = AppSettings.serializer().descriptor
        val fields = (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet()
        val allCategoryFields = SyncExclusionCategory.entries.flatMap { it.fields }
        assertEquals(allCategoryFields.size, allCategoryFields.toSet().size)
        // Search history and reading statistics are snapshot sections, not settings.
        val sections = setOf(SyncExclusions.SEARCH_HISTORY, SyncExclusions.READING_STATISTICS)
        assertTrue(allCategoryFields.all { it in fields || it in sections })
        assertTrue("theme_mode" in SyncExclusionCategory.Appearance.fields)
        assertTrue("explore_pages" in SyncExclusionCategory.Browsing.fields)
        assertTrue(
            SyncExclusionCategory.Favorites.fields.containsAll(
                setOf(
                    "followUpdatesFolder",
                    "followUpdatesFolders",
                    "followUpdatesAllFolders",
                    "followUpdatesIntervalHours",
                ),
            ),
        )
    }

    @Test
    fun sensitiveLocalSettingsStayExcludedAfterEveryCategoryIsCleared() {
        var value = "futureOption"
        SyncExclusionCategory.entries.forEach { value = SyncExclusions.setSelected(value, it, true) }
        SyncExclusionCategory.entries.forEach { value = SyncExclusions.setSelected(value, it, false) }
        val settings =
            AppSettings(
                disableSyncFields = value,
                webdav = listOf("server", "user", "secret"),
                backupWebdav = listOf("archive", "user", "archive-secret"),
            )
        val snapshot = SyncExclusions.snapshot(settings, listOf(SearchHistoryEntry("query")))
        val exported = snapshot.getValue("settings").jsonObject
        assertEquals("futureOption", value)
        assertTrue(SyncExclusions.alwaysExcludedFields.none { it in exported })
        assertFalse(snapshot.toString().contains("secret"))
        assertEquals(JsonArray(listOf(JsonPrimitive("query"))), snapshot["searchHistory"])
    }

    @Test
    fun eachSelectedCategoryIsOmittedFromSnapshot() {
        SyncExclusionCategory.entries.forEach { category ->
            val value = SyncExclusions.setSelected("", category, true)
            val snapshot =
                SyncExclusions.snapshot(
                    AppSettings(disableSyncFields = value),
                    listOf(SearchHistoryEntry("query")),
                )
            val exported = snapshot.getValue("settings").jsonObject
            assertTrue(category.fields.none { it in exported })
            assertEquals(category != SyncExclusionCategory.SearchHistory, "searchHistory" in snapshot)
        }
    }

    @Test
    fun legacyFollowUpdatesExclusionExpandsWithoutChangingStoredFields() {
        val legacy = "followUpdatesFolder,futureOption"
        val followUpdatesFields =
            setOf(
                "followUpdatesFolder",
                "followUpdatesFolders",
                "followUpdatesAllFolders",
                "followUpdatesIntervalHours",
            )
        assertEquals(setOf("followUpdatesFolder", "futureOption"), SyncExclusions.parse(legacy))
        assertTrue(SyncExclusions.excludedFields(legacy).containsAll(followUpdatesFields))
        assertEquals(4, SyncExclusions.selectedCount(legacy, SyncExclusionCategory.Favorites))
        val settings =
            AppSettings(
                disableSyncFields = legacy,
                followUpdatesFolder = "private-folder",
                followUpdatesFolders = listOf("private-folder", "another-folder"),
                followUpdatesAllFolders = true,
                followUpdatesIntervalHours = 6,
            )
        val exported = SyncExclusions.snapshot(settings, emptyList()).getValue("settings").jsonObject
        assertTrue(followUpdatesFields.none { it in exported })
        assertTrue("futureOption" in SyncExclusions.excludedFields(legacy))
        assertEquals(legacy, settings.disableSyncFields)
    }

    @Test
    fun historyOmissionAndExclusionPreserveLocalButExplicitEmptyClears() {
        val local = listOf(SearchHistoryEntry("private"))
        assertEquals(local, SyncExclusions.incomingSearchHistory(JsonObject(emptyMap()), local, ""))
        val empty = JsonObject(mapOf("searchHistory" to JsonArray(emptyList())))
        assertEquals(emptyList(), SyncExclusions.incomingSearchHistory(empty, local, ""))
        assertEquals(local, SyncExclusions.incomingSearchHistory(empty, local, "searchHistory"))
        val invalid = JsonObject(mapOf("searchHistory" to JsonPrimitive("invalid")))
        assertEquals(local, SyncExclusions.incomingSearchHistory(invalid, local, ""))
    }
}
