package com.lings.venera.data

import app.cash.sqldelight.db.SqlDriver
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.AuthenticationResult
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.PickedFile
import com.lings.venera.platform.PlatformServices
import com.lings.venera.platform.VolumeKeyEvent
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderImageSaverTest {
    @Test
    fun firstSaveRemembersDirectoryAndLaterSavesDoNotOpenPickerOrOverwrite() =
        withSaver { fixture ->
            val first = fixture.save()
            assertEquals((fixture.defaultDirectory / "page.jpg").toString(), first)
            assertEquals(fixture.defaultDirectory.toString(), fixture.store.settings.value.readerImageSaveDirectory)
            val reloaded = SettingsStore(FileSystem.SYSTEM, fixture.root).also { it.load() }
            val saver = ReaderImageSaver(fixture.platform, reloaded, FileSystem.SYSTEM)
            FileSystem.SYSTEM.write(fixture.image) { writeUtf8("second image") }
            val second = saver.save(fixture.image, "page.jpg", "image/jpeg")
            assertEquals((fixture.defaultDirectory / "page (1).jpg").toString(), second)
            assertEquals(1, fixture.platform.pickerCalls)
            assertEquals("first image", FileSystem.SYSTEM.read(first!!.toPath()) { readUtf8() })
            assertEquals("second image", FileSystem.SYSTEM.read(second!!.toPath()) { readUtf8() })
        }

    @Test
    fun longPressUsesOneTimeDirectoryAndNextClickStillUsesDefault() =
        withSaver { fixture ->
            fixture.save()
            fixture.platform.selection = fixture.otherDirectory.toString()
            assertEquals((fixture.otherDirectory / "page.jpg").toString(), fixture.save(chooseDirectory = true))
            assertEquals(fixture.defaultDirectory.toString(), fixture.store.settings.value.readerImageSaveDirectory)
            assertEquals((fixture.defaultDirectory / "page (1).jpg").toString(), fixture.save())
            assertEquals(2, fixture.platform.pickerCalls)
        }

    @Test
    fun firstLongPressAlsoEstablishesDefault() =
        withSaver { fixture ->
            fixture.save(chooseDirectory = true)
            assertEquals(fixture.defaultDirectory.toString(), fixture.store.settings.value.readerImageSaveDirectory)
            fixture.save()
            assertEquals(1, fixture.platform.pickerCalls)
        }

    @Test
    fun cancelledFirstSaveAndOneTimeSaveLeaveSettingsAndFilesUntouched() =
        withSaver { fixture ->
            fixture.platform.selection = null
            assertNull(fixture.save())
            assertNull(fixture.store.settings.value.readerImageSaveDirectory)
            assertTrue(FileSystem.SYSTEM.list(fixture.defaultDirectory).isEmpty())
            fixture.platform.selection = fixture.defaultDirectory.toString()
            fixture.save()
            fixture.platform.selection = null
            assertNull(fixture.save(chooseDirectory = true))
            assertEquals(fixture.defaultDirectory.toString(), fixture.store.settings.value.readerImageSaveDirectory)
            assertEquals(1, FileSystem.SYSTEM.list(fixture.defaultDirectory).size)
        }

    @Test
    fun settingsCanSetAndChangeDefaultWithoutSavingAnImage() =
        withSaver { fixture ->
            assertTrue(fixture.saver.selectDefaultDirectory())
            fixture.platform.selection = fixture.otherDirectory.toString()
            assertTrue(fixture.saver.selectDefaultDirectory())
            fixture.platform.selection = null
            assertFalse(fixture.saver.selectDefaultDirectory())
            assertEquals((fixture.otherDirectory / "page.jpg").toString(), fixture.save())
            assertTrue(FileSystem.SYSTEM.list(fixture.defaultDirectory).isEmpty())
            assertEquals(3, fixture.platform.pickerCalls)
        }

    @Test
    fun unavailableDefaultReportsFailureAndCanBeChanged() =
        withSaver { fixture ->
            fixture.store.update { it.copy(readerImageSaveDirectory = (fixture.root / "missing").toString()) }
            assertFailsWith<okio.IOException> { fixture.save() }
            assertEquals(0, fixture.platform.pickerCalls)
            assertTrue(fixture.saver.selectDefaultDirectory())
            assertEquals((fixture.defaultDirectory / "page.jpg").toString(), fixture.save())
        }

    @Test
    fun directoryStaysLocalWhenSyncingSettings() =
        withSaver { fixture ->
            fixture.saver.selectDefaultDirectory()
            assertFalse(
                "readerImageSaveDirectory" in
                    fixture.store
                        .syncSnapshot()
                        .getValue("settings")
                        .jsonObject,
            )
            fixture.store.applySyncSnapshot(
                JsonObject(
                    mapOf(
                        "settings" to
                            JsonObject(mapOf("readerImageSaveDirectory" to JsonPrimitive("other-device-path"))),
                    ),
                ),
            )
            assertEquals(fixture.defaultDirectory.toString(), fixture.store.settings.value.readerImageSaveDirectory)
        }

    @Test
    fun failedDefaultPersistenceDoesNotWriteImage() =
        withSaver { fixture ->
            // A directory at the temporary settings filename makes the settings write fail.
            FileSystem.SYSTEM.createDirectory(fixture.root / "appdata.json.tmp")
            assertFailsWith<okio.IOException> { fixture.save() }
            assertNull(fixture.store.settings.value.readerImageSaveDirectory)
            assertTrue(FileSystem.SYSTEM.list(fixture.defaultDirectory).isEmpty())
        }
}

private fun withSaver(block: suspend (ImageSaverFixture) -> Unit) =
    runBlocking {
        val root = Files.createTempDirectory("venera-reader-image-save").toFile().toOkioPath()
        try {
            val fixture = ImageSaverFixture(root)
            fixture.store.load()
            block(fixture)
        } finally {
            FileSystem.SYSTEM.deleteRecursively(root)
        }
    }

private class ImageSaverFixture(
    val root: Path,
) {
    val defaultDirectory = (root / "default").also { FileSystem.SYSTEM.createDirectory(it) }
    val otherDirectory = (root / "other").also { FileSystem.SYSTEM.createDirectory(it) }
    val image = (root / "source.jpg").also { FileSystem.SYSTEM.write(it) { writeUtf8("first image") } }
    val platform = ImageSaveTestPlatform(root).apply { selection = defaultDirectory.toString() }
    val store = SettingsStore(FileSystem.SYSTEM, root)
    val saver = ReaderImageSaver(platform, store, FileSystem.SYSTEM)

    suspend fun save(chooseDirectory: Boolean = false): String? =
        saver.save(image, "page.jpg", "image/jpeg", chooseDirectory)
}

private class ImageSaveTestPlatform(
    root: Path,
) : PlatformServices {
    var selection: String? = null
    var pickerCalls = 0
    override val platform = AppPlatform.Windows
    override val paths = AppPaths(root, root / "cache")
    override val databasePath = root / "venera.db"
    override val versionName = "test"
    override val systemLocale = "en_US"
    override val incomingLinks = emptyFlow<String>()
    override val volumeKeyEvents = emptyFlow<VolumeKeyEvent>()

    override suspend fun pickImageSaveDirectory(): String? {
        pickerCalls++
        return selection
    }

    override fun createDatabaseDriver(): SqlDriver = error("Unused")

    override suspend fun pickFiles(filters: List<FilePickerFilter>, allowMultiple: Boolean) = emptyList<PickedFile>()

    override suspend fun pickDirectory(): Path? = null

    override suspend fun saveFile(suggestedName: String, bytes: ByteArray, filter: FilePickerFilter?): String =
        error(
            "Unused",
        )

    override suspend fun readClipboardText(): String? = null

    override suspend fun writeClipboardText(text: String) = Unit

    override fun openUrl(url: String) = false

    override fun shareText(text: String) = false

    override fun shareFile(path: Path, mimeType: String?) = false

    override suspend fun authenticate(reason: String) = AuthenticationResult.Unavailable

    override fun setKeepScreenOn(enabled: Boolean) = Unit

    override fun setVolumeKeyHandlingEnabled(enabled: Boolean) = Unit

    override fun close() = Unit
}
