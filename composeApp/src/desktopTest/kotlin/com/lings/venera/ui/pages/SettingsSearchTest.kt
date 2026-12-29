package com.lings.venera.ui.pages

import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.auto_sync_data
import com.lings.venera.generated.resources.night_filter_intensity
import com.lings.venera.generated.resources.source_repositories
import com.lings.venera.generated.resources.turn_page_by_volume_keys
import com.lings.venera.platform.AppPlatform
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.withDeviceReaderSettingsEnabled
import com.lings.venera.settings.withReaderSetting
import com.lings.venera.ui.AppRoute
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsSearchTest {
    @Test
    fun searchRanksExactTitlesThenPartialTitlesBeforeAliasesAndPaths() {
        val items =
            listOf(
                SettingResult("History", "Library", AppRoute.History, "webdav archive"),
                SettingResult("WebDAV Proxy", "Network", AppRoute.NetworkSettings),
                SettingResult("WebDAV", "Backup", AppRoute.Backup),
            )
        assertEquals(items.reversed(), items.matchingSettings(settingTerms("   WebDAV  ")))
        assertEquals(listOf(items[1]), items.matchingSettings(settingTerms("NETWORK  webDav\tproxy")))
        assertEquals(listOf(items[0]), items.matchingSettings(settingTerms("archive")))
        assertTrue(items.matchingSettings(settingTerms(" ")).isEmpty())
    }

    @Test
    fun indexTracksPlatformAndConditionalSettingsAndNeverSearchesUserValues() =
        runBlocking {
            val settings = AppSettings(webdav = listOf("https://private.invalid", "account", "private-value"))
            val desktop = settingsIndex(settings, AppPlatform.MacOS, dynamicColors = false, blur = true)
            val android =
                settingsIndex(
                    settings.copy(dynamicColorEnabled = true, readerNightFilter = "warm"),
                    AppPlatform.Android,
                    dynamicColors = true,
                    blur = false,
                )
            val hidden = getString(Res.string.turn_page_by_volume_keys)
            val night = getString(Res.string.night_filter_intensity)
            assertFalse(desktop.any { it.title == hidden || it.title == night })
            assertTrue(android.any { it.title == hidden })
            assertTrue(android.any { it.title == night })
            val localOverride =
                settings
                    .copy(deviceId = "desktop")
                    .withDeviceReaderSettingsEnabled(true)
                    .withReaderSetting("readerNightFilter", JsonPrimitive("dim"))
            val localIndex = settingsIndex(localOverride, AppPlatform.Windows, dynamicColors = false, blur = true)
            assertTrue(localIndex.any { it.title == night })
            assertTrue(desktop.any { it.route == AppRoute.ReaderKeyBindings })
            assertFalse(android.any { it.route == AppRoute.ReaderKeyBindings })
            assertTrue(desktop.matchingSettings(settingTerms("private-value")).isEmpty())
            val title = getString(Res.string.auto_sync_data)
            assertEquals(
                AppRoute.Setting(AppRoute.Backup, 2, title),
                desktop.matchingSettings(settingTerms(title)).first().route,
            )
            assertEquals(
                AppRoute.Setting(AppRoute.Backup, 2, "WebDAV"),
                desktop.matchingSettings(settingTerms("WebDAV")).first().route,
            )
            assertEquals(
                AppRoute.SourceRepositories,
                desktop
                    .first {
                        it.title ==
                            getString(Res.string.source_repositories)
                    }.route,
            )
        }
}
