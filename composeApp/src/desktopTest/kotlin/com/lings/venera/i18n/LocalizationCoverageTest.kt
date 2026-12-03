package com.lings.venera.i18n

import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.reader_actions
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LocalizationCoverageTest {
    @Test
    fun kotlinSourcesContainNoHardcodedHanText() {
        val root = projectRoot()
        val offenders =
            listOf("composeApp", "androidApp", "desktopApp")
                .flatMap { module ->
                    Files.walk(root.resolve(module)).use { paths ->
                        paths
                            // Localized UI fixtures intentionally contain non-English text.
                            .filter { path ->
                                path.none { segment -> segment.toString() in EXCLUDED_SOURCE_DIRECTORIES }
                            }.filter { path -> path.extension in setOf("kt", "kts") }
                            .filter { path -> HAN_TEXT.containsMatchIn(path.readText()) }
                            .map { path -> root.relativize(path).toString() }
                            .toList()
                    }
                }
        assertTrue(offenders.isEmpty(), "Hardcoded Han text found in: ${offenders.joinToString()}")
    }

    @Test
    fun nativeResourceLocalesHaveMatchingEntriesAndParameters() {
        val root = projectRoot()
        val resources = root.resolve("composeApp/src/commonMain/composeResources")
        val english = readStrings(resources.resolve("values/strings.xml"))
        val simplified = readStrings(resources.resolve("values-zh-rCN/strings.xml"))
        val traditional = readStrings(resources.resolve("values-zh-rTW/strings.xml"))
        assertEquals(english.keys, simplified.keys, "Simplified Chinese resource keys differ")
        assertEquals(english.keys, traditional.keys, "Traditional Chinese resource keys differ")
        english.forEach { (name, value) ->
            val expected = FORMAT_ARGUMENT.findAll(value).map { it.value }.toSet()
            assertEquals(expected, FORMAT_ARGUMENT.findAll(simplified.getValue(name)).map { it.value }.toSet(), name)
            assertEquals(expected, FORMAT_ARGUMENT.findAll(traditional.getValue(name)).map { it.value }.toSet(), name)
        }
    }

    @Test
    fun dynamicKeysResolveToNativeResources() {
        val missing = DYNAMIC_TRANSLATION_KEYS.filter { uiStringResource(it) == null }
        assertTrue(missing.isEmpty(), "Missing native resources: ${missing.sorted().joinToString()}")
    }

    @Test
    fun nativeResourcesSelectTraditionalChinese() =
        runBlocking {
            val original = Locale.getDefault()
            try {
                Locale.setDefault(Locale.TRADITIONAL_CHINESE)
                assertNotEquals("Reader Actions", getString(Res.string.reader_actions))
            } finally {
                Locale.setDefault(original)
            }
        }

    @Test
    fun contentLocalizationDefersChineseDictionaries() {
        val localization = ContentLocalization("zh_HK")
        assertEquals("zh_TW", localization.state.value.locale)
        assertFalse(localization.state.value.tagsReady)
        localization.setLanguage("en_US")
        assertTrue(localization.state.value.tagsReady)
    }
}

private fun projectRoot(): Path =
    generateSequence(Path.of(System.getProperty("user.dir")).toAbsolutePath()) { path -> path.parent }
        .first { path -> path.resolve("composeApp").isDirectory() }

private val HAN_TEXT = Regex("\\p{IsHan}")

private val EXCLUDED_SOURCE_DIRECTORIES =
    setOf("build", "commonTest", "desktopTest", "androidHostTest", "test", "androidTest")

private val FORMAT_ARGUMENT = Regex($$"""%\d+\$s""")

private fun readStrings(path: Path): Map<String, String> {
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(path.toFile())
    val nodes = document.getElementsByTagName("string")
    return buildMap {
        repeat(nodes.length) { index ->
            val node = nodes.item(index)
            put(node.attributes.getNamedItem("name").nodeValue, node.textContent)
        }
    }
}

private val DYNAMIC_TRANSLATION_KEYS =
    setOf(
        "Add",
        "All",
        "Archive files",
        "Author",
        "Authors",
        "Blue",
        "Brief",
        "Cancelled",
        "Categories",
        "Change PIN and enable",
        "Check Now",
        "Checking",
        "Chinese",
        "Comics",
        "Completed",
        "Continuous",
        "Cookies",
        "Custom",
        "Dark",
        "Deleting",
        "Detailed",
        "Done",
        "Double Tap",
        "Downloading",
        "EhViewer downloads",
        "End",
        "English",
        "Error",
        "Explore",
        "Failed",
        "Favorited",
        "Favorites",
        "Gallery (Left to Right)",
        "Gallery (Right to Left)",
        "Gallery (Top to Bottom)",
        "Green",
        "Home",
        "Info",
        "Install",
        "Installing",
        "Japanese",
        "Last Half Year",
        "Last Month",
        "Last Week",
        "Last Year",
        "Light",
        "Load next page",
        "Loading",
        "Login with webview",
        "Migrate All",
        "Migrate Selected",
        "Multiple archive files",
        "Multiple Comics",
        "Name Asc",
        "Name Desc",
        "New PIN",
        "Next",
        "No comics in this folder",
        "No new updates",
        "None",
        "Not enable",
        "Not favorited",
        "Off",
        "On",
        "Orange",
        "Paging",
        "Password",
        "Paused",
        "PIN",
        "Pink",
        "Press position",
        "Purple",
        "Queued",
        "Read",
        "Read Later",
        "Red",
        "Remove",
        "Remove from Read Later",
        "Restore local downloads",
        "Restoring",
        "Screen center",
        "Select",
        "Set PIN and enable",
        "Show all",
        "Simplified Chinese",
        "Single Comic",
        "Start",
        "Swipe",
        "System",
        "Tags",
        "Time Asc",
        "Time Desc",
        "Time Newest",
        "Time Oldest",
        "Title",
        "Traditional Chinese",
        "UnCompleted",
        "Unlike",
        "Update",
        "Updates only",
        "Updating",
        "Uploading",
        "View Detail",
        "Warning",
        "Webtoon",
        "White",
    )
