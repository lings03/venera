package com.lings.venera.settings

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReaderSettingsSupportTest {
    @Test
    fun unrelatedComicsReuseTheNormalizedSettingsAndMalformedOverridesInheritPerField() {
        val fields =
            mapOf(
                "enabled" to JsonPrimitive(1),
                "enablePageAnimation" to JsonPrimitive("0"),
                "readerMode" to JsonPrimitive("WEBTOON"),
                "readerPageMargin" to JsonPrimitive(99),
                "preloadImageCount" to JsonObject(emptyMap()),
                "readerTapZones" to JsonObject(mapOf("left" to JsonPrimitive("next"))),
                "deviceId" to JsonPrimitive("foreign"),
                "language" to JsonPrimitive("en_US"),
            )
        val settings =
            AppSettings(
                deviceId = "local",
                language = "zh_TW",
                comicSpecificSettings = mapOf("comic@source" to fields),
            ).normalized()
        assertSame(settings, settings.effectiveReaderSettings("other", "source"))
        val source =
            settings
                .withSourceReaderSettingsEnabled("source", true)
                .withReaderSetting("preloadImageCount", JsonPrimitive(13), sourceKey = "source")
        val effective = source.effectiveReaderSettings("comic", "source")
        assertSame(settings.comicSpecificSettings, effective.comicSpecificSettings)
        assertEquals("local", effective.deviceId)
        assertEquals("zh_TW", effective.language)
        assertEquals("webtoon", effective.readerMode)
        assertFalse(effective.enablePageAnimation)
        assertEquals(MAX_READER_PAGE_MARGIN, effective.readerPageMargin)
        assertEquals(13, effective.preloadImageCount)
        assertEquals("next", effective.readerTapZones.left)
        assertEquals("next", effective.readerTapZones.right)
        assertEquals("WEBTOON", (fields["readerMode"] as JsonPrimitive).content)
    }

    @Test
    fun readerOverridesApplyPerFieldInComicSourceDeviceGlobalOrder() {
        val settings =
            AppSettings(deviceId = "device")
                .withDeviceReaderSettingsEnabled(true)
                .withReaderSetting("readerMode", JsonPrimitive("continuousTopToBottom"))
                .withReaderSetting("preloadImageCount", JsonPrimitive(10))
                .withSourceReaderSettingsEnabled("source", true)
                .withReaderSetting("readerMode", JsonPrimitive("galleryRightToLeft"), sourceKey = "source")
                .withReaderSetting("enableTapToTurnPages", JsonPrimitive(false), sourceKey = "source")
                .withComicReaderSettingsEnabled("comic", "source", true, "Comic title")
                .withReaderSetting("readerMode", JsonPrimitive("galleryTopToBottom"), "comic", "source")

        val comic = settings.effectiveReaderSettings("comic", "source")
        assertEquals("galleryTopToBottom", comic.readerMode)
        assertEquals(10, comic.preloadImageCount)
        assertFalse(comic.enableTapToTurnPages)
        assertTrue(comic.enablePageAnimation)
        assertEquals("galleryRightToLeft", settings.effectiveReaderSettings("other", "source").readerMode)
        assertEquals("continuousTopToBottom", settings.effectiveReaderSettings("comic", "other").readerMode)
        assertEquals("continuousTopToBottom", settings.effectiveReaderSettings(null, null).readerMode)
        assertEquals("galleryLeftToRight", settings.readerMode)
    }

    @Test
    fun editingASourceDoesNotChangeAnEnabledComicOverride() {
        val settings =
            AppSettings()
                .withSourceReaderSettingsEnabled("source", true)
                .withComicReaderSettingsEnabled("comic", "source", true)
                .withReaderSetting("readerMode", JsonPrimitive("galleryTopToBottom"), "comic", "source")
                .withReaderSetting("readerMode", JsonPrimitive("continuousTopToBottom"), sourceKey = "source")

        assertEquals("galleryTopToBottom", settings.effectiveReaderSettings("comic", "source").readerMode)
        assertEquals("continuousTopToBottom", settings.effectiveReaderSettings(null, "source").readerMode)
        assertEquals("continuousTopToBottom", settings.effectiveReaderSettings("other", "source").readerMode)
        assertEquals("galleryLeftToRight", settings.effectiveReaderSettings("other", "another-source").readerMode)
        assertTrue(settings.deviceSpecificSettings.isEmpty())
    }

    @Test
    fun disabledOverridesRetainValuesAndClearingRestoresInheritedSettings() {
        val settings =
            AppSettings(deviceId = "device")
                .withDeviceReaderSettingsEnabled(true)
                .withReaderSetting("readerMode", JsonPrimitive("galleryRightToLeft"))
                .withSourceReaderSettingsEnabled("source", true)
                .withReaderSetting("readerMode", JsonPrimitive("continuousTopToBottom"), sourceKey = "source")
                .withComicReaderSettingsEnabled("comic", "source", true)
                .withReaderSetting("readerMode", JsonPrimitive("galleryTopToBottom"), "comic", "source")
        val disabledComic = settings.withComicReaderSettingsEnabled("comic", "source", false)
        assertEquals("continuousTopToBottom", disabledComic.effectiveReaderSettings("comic", "source").readerMode)
        val disabledSource = disabledComic.withSourceReaderSettingsEnabled("source", false)
        assertEquals("galleryRightToLeft", disabledSource.effectiveReaderSettings("comic", "source").readerMode)
        assertEquals(
            "continuousTopToBottom",
            disabledSource
                .withSourceReaderSettingsEnabled(
                    "source",
                    true,
                ).effectiveReaderSettings("comic", "source")
                .readerMode,
        )
        assertEquals(settings, disabledComic.withComicReaderSettingsEnabled("comic", "source", true))

        val clearedSource = settings.clearSourceReaderSettings("source")
        assertTrue(clearedSource.sourceSpecificSettings.isEmpty())
        assertEquals("galleryTopToBottom", clearedSource.effectiveReaderSettings("comic", "source").readerMode)
        val clearedComic = clearedSource.clearComicReaderSettings("comic", "source")
        assertEquals("galleryRightToLeft", clearedComic.effectiveReaderSettings("comic", "source").readerMode)
        assertEquals(
            "galleryLeftToRight",
            clearedComic.clearDeviceReaderSettings().effectiveReaderSettings("comic", "source").readerMode,
        )
    }

    @Test
    fun disabledLayersSaveChangesToTheNextEnabledLayer() {
        val sourceSettings =
            AppSettings(deviceId = "device")
                .withDeviceReaderSettingsEnabled(true)
                .withSourceReaderSettingsEnabled("source", true)
                .withComicReaderSettingsEnabled("comic", "source", false)
                .withReaderSetting("readerMode", JsonPrimitive("galleryRightToLeft"), "comic", "source")
        assertEquals("galleryRightToLeft", sourceSettings.effectiveReaderSettings("other", "source").readerMode)
        assertFalse("readerMode" in sourceSettings.comicSpecificSettings.getValue("comic@source"))
        val deviceSettings =
            sourceSettings
                .withSourceReaderSettingsEnabled("source", false)
                .withReaderSetting("readerMode", JsonPrimitive("continuousTopToBottom"), "comic", "source")
        assertEquals("continuousTopToBottom", deviceSettings.effectiveReaderSettings("other", "other").readerMode)
        val globalSettings =
            deviceSettings
                .withDeviceReaderSettingsEnabled(false)
                .withReaderSetting("readerMode", JsonPrimitive("galleryTopToBottom"), "comic", "source")
        assertEquals("galleryTopToBottom", globalSettings.readerMode)
    }

    @Test
    fun managementKeepsDisabledAndLegacyEntriesAndTargetsTheirExactKeys() {
        val comicId = "https://example.com/@artist/comic"
        val settings =
            AppSettings()
                .withSourceReaderSettingsEnabled("source", false)
                .withComicReaderSettingsEnabled(comicId, "source", true, "Comic title")
                .withComicReaderSettingsEnabled("legacy", "source", false)
        val entries = settings.readerSettingsOverrideEntries()
        assertEquals(3, entries.size)
        val comic = entries.single { it.title == "Comic title" }
        assertEquals(comicId, comic.comicId)
        assertEquals("source", comic.sourceKey)
        val source = entries.single { !it.isComic }
        assertFalse(source.enabled)
        assertTrue(settings.withReaderSettingsOverrideEnabled(source, true).isSourceReaderSettingsEnabled("source"))
        val disabledComic = settings.withReaderSettingsOverrideEnabled(comic, false)
        assertFalse(disabledComic.isComicReaderSettingsEnabled(comicId, "source"))
        assertEquals("Comic title", disabledComic.readerSettingsOverrideEntries().single { it.key == comic.key }.title)
        val cleared = settings.clearReaderSettingsOverride(comic).clearReaderSettingsOverride(source)
        assertEquals(listOf("legacy@source"), cleared.readerSettingsOverrideEntries().map { it.key })
        assertEquals(cleared, cleared.withReaderSettingsOverrideEnabled(comic, true))
    }

    @Test
    fun sourceSettingsAndComicTitlesSurviveReloadAndNormalization() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-settings-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            try {
                val store = SettingsStore(fileSystem, root).also { it.load() }
                store.update {
                    it
                        .withSourceReaderSettingsEnabled("source", true)
                        .withReaderSetting("readerMode", JsonPrimitive("CONTINUOUSTopToBottom"), sourceKey = "source")
                        .withComicReaderSettingsEnabled("comic", "source", false, "漫画名称")
                }
                val reloaded = SettingsStore(fileSystem, root).also { it.load() }.settings.value
                assertTrue(reloaded.isSourceReaderSettingsEnabled("source"))
                assertFalse(reloaded.isComicReaderSettingsEnabled("comic", "source"))
                assertEquals("continuousTopToBottom", reloaded.effectiveReaderSettings("comic", "source").readerMode)
                assertEquals("漫画名称", reloaded.readerSettingsOverrideEntries().single { it.isComic }.title)
                store.update { it.clearSourceReaderSettings("source").clearComicReaderSettings("comic", "source") }
                val cleared = SettingsStore(fileSystem, root).also { it.load() }.settings.value
                assertTrue(cleared.readerSettingsOverrideEntries().isEmpty())
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }
}
