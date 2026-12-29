
package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.i18n.LocalContentLocalization
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.source.TestPlatformServices
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalAppContainer
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class SourceManagementUiTest {
    @Test
    fun installedSourcesOpenManagementWithoutTogglingAndCanBeFiltered() =
        runBlocking {
            withSourceFixture { container ->
                val routes = mutableListOf<AppRoute>()
                withSourceScene(container, content = { SourcesPage(container, {}, routes::add) }) { scene ->
                    scene.await { scene.hasText("星河漫画") }
                    scene.capture("sources-installed")
                    scene.tap("星河漫画")
                    assertEquals(listOf<AppRoute>(AppRoute.SourceSettings("source_fixture")), routes)
                    assertTrue(
                        container.sourceService.sources.value
                            .single()
                            .enabled,
                    )
                    scene.input("missing source")
                    scene.await { scene.hasText("No results") }
                    assertFalse(scene.hasText("星河漫画"))
                    scene.input(" SOURCE_fixture ")
                    scene.await { scene.hasText("星河漫画") }
                    scene.tap("Enable source · 星河漫画", icon = true)
                    scene.await {
                        !container.sourceService.sources.value
                            .single()
                            .enabled
                    }
                    assertEquals(1, routes.size, "The switch must not also open the source")
                    scene.click("Add comic source", icon = true)
                    scene.await { scene.hasText("URL") }
                    scene.capture("sources-add-dialog")
                }
            }
        }

    @Test
    fun accountAndOptionsShareOnePageAndSavingPersistsTheDraft() =
        runBlocking {
            withSourceFixture { container ->
                assertIs<AppResult.Success<Unit>>(container.sourceService.login("source_fixture", "reader", "password"))
                for ((width, scale) in listOf(390 to 1f, 320 to 1.6f, 1100 to 1f)) {
                    val initial =
                        assertIs<AppResult.Success<JsonObject>>(
                            container.sourceService.sourceSettings("source_fixture"),
                        ).value
                    val expectedQuality = (initial["quality"] as? JsonPrimitive)?.booleanOrNull != true
                    var backCount = 0
                    withSourceScene(
                        container,
                        width,
                        scale,
                        content = { SourceSettingsPage(container, "source_fixture", { backCount++ }, {}) },
                    ) { scene ->
                        scene.await { scene.hasText("Premium") }
                        assertTrue(scene.hasText("Account"))
                        scene.assertAccountAlignment("Account", "Logged in", "Account actions")
                        assertFalse(scene.hasText("Log out"), "Logout belongs in the account menu, not a separate row")
                        scene.capture("source-management-$width")
                        scene.scrollTo("Image quality")
                        scene.click("Image quality")
                        scene.await { scene.hasText("1 unsaved changes") }
                        val save = scene.action("Save")
                        assertTrue(save.boundsInRoot.left >= 0 && save.boundsInRoot.right <= width)
                        assertTrue(save.boundsInRoot.bottom <= 1000)
                        scene.capture("source-management-save-$width")
                        scene.click("Back", icon = true)
                        scene.await { scene.hasText("Discard unsaved changes?") }
                        assertEquals(0, backCount)
                        scene.click("Cancel")
                        scene.click("Save")
                        scene.await { !scene.hasText("1 unsaved changes") }
                        val saved =
                            assertIs<AppResult.Success<JsonObject>>(
                                container.sourceService.sourceSettings("source_fixture"),
                            )
                        assertEquals(JsonPrimitive(expectedQuality), saved.value["quality"])
                        assertEquals(0, backCount)
                        if (width == 390) {
                            scene.click("Account actions", icon = true)
                            scene.await { scene.hasText("Log out") }
                            scene.click("Log out")
                            scene.await { scene.hasText("Log out from this comic source account?") }
                            scene.click("Cancel")
                            assertTrue(container.sourceService.isLoggedIn("source_fixture"))
                        }
                    }
                }
            }
        }

    @Test
    fun editActionIsVisibleAndEditorReportsFailedAndSuccessfulSavesBeforeBack() =
        runBlocking {
            withSourceFixture { container ->
                val routes = mutableListOf<AppRoute>()
                withSourceScene(container, content = {
                    SourceSettingsPage(container, "source_fixture", {}, routes::add)
                }) { scene ->
                    scene.await { scene.hasText("Image quality") }
                    scene.click("Edit source code", icon = true)
                    assertEquals(listOf<AppRoute>(AppRoute.SourceCodeEditor("source_fixture")), routes)
                }
                val original =
                    assertIs<AppResult.Success<String>>(
                        container.sourceService.sourceCode("source_fixture"),
                    ).value
                var backCount = 0
                withSourceScene(container, content = {
                    SourceCodeEditorPage(container, "source_fixture", { backCount++ })
                }) { scene ->
                    scene.await { scene.hasInput() }
                    assertTrue(scene.action("Save", icon = true).config.contains(SemanticsProperties.Disabled))
                    scene.input("class BrokenSource extends ComicSource {")
                    scene.await { scene.hasText("Unsaved changes") }
                    scene.click("Save", icon = true)
                    scene.await { scene.hasTextStartingWith("Could not save:") }
                    assertEquals(
                        "1.2.0",
                        container.sourceService.sources.value
                            .single()
                            .version,
                    )
                    scene.capture("source-editor-save-failure")
                    scene.click("Back", icon = true)
                    scene.await { scene.hasText("Discard unsaved changes?") }
                    assertEquals(0, backCount)
                    scene.click("Cancel")
                    scene.await { !scene.hasText("Discard unsaved changes?") }
                    scene.input(original.replace("1.2.0", "1.3.0"))
                    scene.click("Save", icon = true)
                    scene.await { scene.hasText("Saved") }
                    assertEquals(
                        "1.3.0",
                        container.sourceService.sources.value
                            .single()
                            .version,
                    )
                    assertTrue(scene.action("Save", icon = true).config.contains(SemanticsProperties.Disabled))
                    scene.capture("source-editor-save-success")
                    scene.click("Back", icon = true)
                    assertEquals(1, backCount)
                    assertFalse(scene.hasText("Discard unsaved changes?"))
                }
            }
        }

    @Test
    fun visibleUpdateActionShowsProgressAndPublishesNewVersionWithoutReopening() =
        runBlocking {
            val updateGate = CountDownLatch(1)
            withSourceFixture(updateVersion = "1.3.0", updateGate = updateGate) { container ->
                try {
                    withSourceScene(container, content = { SourcesPage(container, {}, {}) }) { scene ->
                        scene.await { scene.hasText("Update") }
                        scene.capture("source-update-available")
                        scene.click("Update")
                        scene.await { scene.hasText("Updating") }
                        assertTrue(scene.action("Updating").config.contains(SemanticsProperties.Disabled))
                        scene.capture("source-update-progress")
                        updateGate.countDown()
                        scene.await { scene.hasTextContaining("1.3.0") }
                        assertFalse(scene.hasTextContaining("1.2.0"))
                        assertFalse(scene.hasText("Update"))
                        assertFalse(
                            container.sourceService.availableUpdates.value
                                .containsKey("source_fixture"),
                        )
                        scene.capture("source-update-success")
                    }
                } finally {
                    updateGate.countDown()
                }
            }
        }

    @Test
    fun sourceUpdateActionsFitNarrowLargeTextAndDesktopLayouts() =
        runBlocking {
            withSourceFixture(updateVersion = "1.3.0") { container ->
                for ((width, scale) in listOf(320 to 1.6f, 1100 to 1f)) {
                    withSourceScene(container, width, scale, content = { SourcesPage(container, {}, {}) }) { scene ->
                        scene.await { scene.hasText("Update") }
                        val bounds = scene.action("Update").boundsInRoot
                        assertTrue(bounds.left >= 0 && bounds.right <= width)
                        assertTrue(bounds.height >= 48)
                        scene.capture("source-update-available-$width")
                    }
                    withSourceScene(container, width, scale, content = {
                        SourceSettingsPage(container, "source_fixture", {}, {})
                    }) { scene ->
                        scene.await { scene.hasText("Update") }
                        val bounds = scene.action("Update").boundsInRoot
                        assertTrue(bounds.left >= 0 && bounds.right <= width)
                        assertTrue(bounds.height >= 48)
                        scene.capture("source-management-update-$width")
                        scene.assertSingleLine("Update available")
                    }
                }
            }
        }

    @Test
    fun failedUpdateKeepsOldVersionAndRetryAvailableOnTheSamePage() =
        runBlocking {
            withSourceFixture(updateVersion = "1.3.0", failFirstUpdate = true) { container ->
                withSourceScene(container, content = { SourcesPage(container, {}, {}) }) { scene ->
                    scene.await { scene.hasText("Update") }
                    scene.click("Update")
                    scene.await { scene.hasTextContaining("HTTP 503") }
                    assertTrue(scene.hasTextContaining("1.2.0"))
                    assertTrue(
                        container.sourceService.availableUpdates.value
                            .containsKey("source_fixture"),
                    )
                    scene.await { scene.hasText("Update") }
                    assertFalse(scene.action("Update").config.contains(SemanticsProperties.Disabled))
                    scene.click("Update")
                    scene.await { scene.hasTextContaining("1.3.0") }
                    assertFalse(scene.hasText("Update"))
                }
            }
        }

    @Test
    fun managementMetadataObservesSourceChangesWhileThePageStaysOpen() =
        runBlocking {
            withSourceFixture { container ->
                withSourceScene(container, content = {
                    SourceSettingsPage(container, "source_fixture", {}, {})
                }) { scene ->
                    scene.await { scene.hasText("1.2.0") }
                    val original =
                        assertIs<AppResult.Success<String>>(
                            container.sourceService.sourceCode("source_fixture"),
                        ).value
                    assertIs<AppResult.Success<*>>(
                        container.sourceService.saveSourceCode("source_fixture", original.replace("1.2.0", "1.3.0")),
                    )
                    scene.await { scene.hasText("1.3.0") }
                    assertFalse(scene.hasText("1.2.0"))
                }
            }
        }

    @Test
    fun compactChineseManagementShowsAccountAndOptionsWithoutDestructiveRows() =
        runBlocking {
            withSourceFixture { container ->
                assertIs<AppResult.Success<Unit>>(container.sourceService.login("source_fixture", "reader", "password"))
                Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
                container.contentLocalization.setLanguage("zh_CN")
                withSourceScene(
                    container,
                    content = { SourceSettingsPage(container, "source_fixture", {}, {}) },
                ) { scene ->
                    scene.await { scene.hasText("原图画质") && scene.hasText("会员状态") }
                    assertFalse(scene.hasText("退出登录"))
                    assertFalse(scene.hasText("卸载"))
                    scene.assertAccountAlignment("账号", "已登录", "账号操作")
                    scene.assertLeftAligned("账号", "会员状态", "原图画质", "图片服务器", "预加载下一章")
                    scene.capture("source-management-aligned-zh")
                }
            }
        }
}

internal suspend fun withSourceFixture(
    updateVersion: String? = null,
    failFirstUpdate: Boolean = false,
    updateGate: CountDownLatch? = null,
    block: suspend (AppContainer) -> Unit,
) {
    val root = withContext(Dispatchers.IO) { Files.createTempDirectory("venera-source-ui-").toFile().toOkioPath() }
    val container = AppContainer(TestPlatformServices(root))
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/index.json") { exchange ->
        val index =
            if (updateVersion == null) {
                "[]"
            } else {
                """
                [{
                    "name": "星河漫画", "key": "source_fixture", "version": "$updateVersion",
                    "url": "http://127.0.0.1:${server.address.port}/update.js"
                }]
                """.trimIndent()
            }
        val body = index.toByteArray()
        exchange.sendResponseHeaders(200, body.size.toLong())
        exchange.responseBody.use { it.write(body) }
    }
    var updateAttempts = 0
    server.createContext("/update.js") { exchange ->
        if (updateGate != null) {
            check(updateGate.await(20, TimeUnit.SECONDS)) { "Update was not released by the UI test" }
        }
        updateAttempts++
        if (failFirstUpdate && updateAttempts == 1) {
            val body = "Please retry".toByteArray()
            exchange.sendResponseHeaders(503, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            return@createContext
        }
        val body =
            """
            class SourceFixture extends ComicSource {
                name = "星河漫画";
                key = "source_fixture";
                version = "$updateVersion";
            }
            """.trimIndent().toByteArray()
        exchange.sendResponseHeaders(200, body.size.toLong())
        exchange.responseBody.use { it.write(body) }
    }
    server.start()
    val originalLocale = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
        FileSystem.SYSTEM.createDirectories(root / "comic_source")
        FileSystem.SYSTEM.write(root / "comic_source" / "fixture.js") {
            writeUtf8(
                """
                class SourceFixture extends ComicSource {
                    name = "星河漫画";
                    key = "source_fixture";
                    version = "1.2.0";
                    account = {
                        login: async () => true,
                        logout: () => {},
                        infoItems: [{ title: "Membership", data: () => "Premium" }]
                    };
                    settings = {
                        quality: { title: "Image quality", type: "switch", default: false },
                        server: {
                            title: "Image server", type: "select", default: "auto",
                            options: [{ value: "auto", text: "Automatic" }, { value: "asia", text: "Asia" }]
                        },
                        preload: { title: "Preload next chapter", type: "switch", default: true },
                        clear: { title: "Clear source cache", type: "callback", buttonText: "Clear", onClick: () => {} }
                    };
                    translation = { zh_CN: {
                        "Membership": "会员状态", "Image quality": "原图画质", "Image server": "图片服务器",
                        "Automatic": "自动选择", "Asia": "亚洲", "Preload next chapter": "预加载下一章",
                        "Clear source cache": "清理源缓存", "Clear": "清理"
                    }};
                }
                """.trimIndent(),
            )
        }
        container.settingsStore.load()
        container.settingsStore.update {
            it.copy(
                language = "en",
                comicSourceListUrl = "http://127.0.0.1:${server.address.port}/index.json",
                checkUpdateOnStart = false,
                blurEffectsEnabled = false,
            )
        }
        container.implicitDataStore.load()
        container.implicitDataStore.put("lastCheckUpdate", JsonPrimitive(System.currentTimeMillis()))
        container.initialize()
        withTimeout(20_000.milliseconds) { container.sourcesReady.first { it } }
        if (updateVersion != null) {
            val candidate =
                container.sourceService
                    .refreshRepositories()
                    .flatMap { it.entries }
                    .single()
            assertIs<AppResult.Success<Unit>>(container.sourceService.bindSource("source_fixture", candidate))
        }
        block(container)
    } finally {
        withContext(NonCancellable) {
            container.sourceService.evaluateJavaScript("1")
            container.close()
            server.stop(0)
            FileSystem.SYSTEM.deleteRecursively(root)
            Locale.setDefault(originalLocale)
        }
    }
}

internal suspend fun withSourceScene(
    container: AppContainer,
    width: Int = 390,
    scale: Float = 1f,
    content: @Composable () -> Unit,
    block: suspend (SourceTestScene) -> Unit,
) = withContext(Dispatchers.Swing) {
    val job = SupervisorJob()
    val scene =
        ImageComposeScene(width, 1000, Density(1f, scale), coroutineContext = Dispatchers.Swing + job) {
            val navigationOwner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(
                LocalAppContainer provides container,
                LocalContentLocalization provides container.contentLocalization,
                LocalResourceLocale provides "en_US",
                LocalVisualEffectsEnabled provides false,
                LocalNavigationEventDispatcherOwner provides navigationOwner,
            ) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                    AppUiHost(content = content)
                }
            }
        }
    try {
        block(SourceTestScene(scene))
    } finally {
        withContext(NonCancellable) {
            scene.close()
            job.cancelAndJoin()
        }
    }
}

internal class SourceTestScene(
    private val scene: ImageComposeScene,
) {
    private var time = 0L

    suspend fun advance() {
        repeat(4) {
            time += 16_666_667
            scene.render(time).close()
            yield()
        }
    }

    fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.sourceNodes() }

    fun hasText(text: String): Boolean = nodes().any { it.sourceText(text) }

    fun hasTextStartingWith(prefix: String): Boolean =
        nodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(prefix) } == true
        }

    fun hasTextContaining(text: String): Boolean =
        nodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains(text) } == true
        }

    fun hasInput(): Boolean = nodes().any { it.config.getOrNull(SemanticsActions.SetText) != null }

    fun assertAccountAlignment(title: String, status: String, menu: String) {
        val titleBounds = nodes().single { it.sourceText(title) }.boundsInRoot
        val statusBounds = nodes().single { it.sourceText(status) }.boundsInRoot
        val menuBounds = action(menu, icon = true).boundsInRoot
        for (bounds in listOf(statusBounds, menuBounds)) {
            assertTrue(
                abs(titleBounds.center.y - bounds.center.y) <= 1f,
                "Account row must share one vertical center: title=$titleBounds, control=$bounds",
            )
        }
    }

    fun assertSingleLine(text: String) {
        val node = nodes().single { it.sourceText(text) }
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(assertNotNull(node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action)(layouts))
        val observed = layouts.single()
        // BasicText semantics can rebuild its paragraph at the incoming maxWidth rather than
        // the rendered width. Check actual glyph extents, as the other UI layout tests do.
        val input = observed.layoutInput
        val layout =
            TextMeasurer(
                input.fontFamilyResolver,
                input.defaultLocaleList,
                input.density,
                input.layoutDirection,
                cacheSize = 0,
            ).measure(
                text = input.text,
                style = input.style,
                overflow = input.overflow,
                softWrap = input.softWrap,
                maxLines = input.maxLines,
                placeholders = input.placeholders,
                constraints = input.constraints.copy(minWidth = observed.size.width, maxWidth = observed.size.width),
            )
        assertEquals(1, observed.lineCount, "'$text' should not break into cramped fragments")
        assertEquals(1, layout.lineCount, "'$text' should fit on one line at its rendered width")
        assertTrue(layout.multiParagraph.height <= observed.size.height + 1f, "'$text' is vertically clipped")
        assertTrue(
            layout.getLineLeft(0) >= -1f && layout.getLineRight(0) <= observed.size.width + 1f,
            "'$text' exceeds its rendered width",
        )
        assertFalse(layout.isLineEllipsized(0), "'$text' must not be ellipsized")
        assertEquals(text.length, layout.getLineEnd(0), "'$text' must remain fully readable")
        assertTrue(
            abs(node.boundsInRoot.width - node.size.width) <= 1f &&
                abs(node.boundsInRoot.height - node.size.height) <= 1f,
            "'$text' must not be clipped by its parent",
        )
    }

    fun assertLeftAligned(vararg labels: String) {
        val leftEdges = labels.map { label -> nodes().single { it.sourceText(label) }.boundsInRoot.left }
        assertTrue(leftEdges.max() - leftEdges.min() <= 1f, "Setting labels must share one left edge: $leftEdges")
    }

    suspend fun await(condition: () -> Boolean) =
        withTimeout(15_000.milliseconds) {
            do {
                advance()
                if (condition()) return@withTimeout
                delay(10.milliseconds)
            } while (true)
        }

    fun action(text: String, icon: Boolean = false): SemanticsNode =
        assertNotNull(
            nodes()
                .filter { node ->
                    node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                        node.sourceNodes().any {
                            if (icon) {
                                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
                            } else {
                                it.sourceText(text)
                            }
                        }
                }.minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height },
            "Missing action '$text'; visible: ${nodes().flatMap {
                it.config
                    .getOrNull(
                        SemanticsProperties.Text,
                    ).orEmpty()
            }}",
        )

    suspend fun click(text: String, icon: Boolean = false) {
        assertTrue(assertNotNull(action(text, icon).config.getOrNull(SemanticsActions.OnClick)?.action).invoke())
        advance()
    }

    suspend fun tap(text: String, icon: Boolean = false) {
        val point = action(text, icon).boundsInRoot.center
        val millis = time / 1_000_000
        scene.sendPointerEvent(PointerEventType.Press, point, timeMillis = millis, type = PointerType.Touch)
        scene.sendPointerEvent(PointerEventType.Release, point, timeMillis = millis + 1, type = PointerType.Touch)
        advance()
    }

    suspend fun input(value: String, fieldIndex: Int? = null) {
        val fields = nodes().filter { it.config.getOrNull(SemanticsActions.SetText) != null }
        val field = if (fieldIndex == null) fields.single() else fields[fieldIndex]
        assertTrue(assertNotNull(field.config.getOrNull(SemanticsActions.SetText)?.action)(AnnotatedString(value)))
        advance()
    }

    suspend fun scrollTo(text: String) {
        repeat(12) {
            if (hasText(text)) return
            val scroll = nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.ScrollBy)?.action }
            assertTrue(scroll(0f, 180f))
            advance()
        }
        assertTrue(hasText(text), "Could not scroll to '$text'")
    }

    suspend fun revealText(text: String) {
        repeat(20) {
            val node = nodes().firstOrNull { it.sourceText(text) }
            if (node != null && node.boundsInRoot.height >= node.size.height - 1f && node.boundsInRoot.width > 0f) {
                return
            }
            val scroll = nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.ScrollBy)?.action }
            assertTrue(scroll(0f, 120f))
            advance()
        }
        val node = assertNotNull(nodes().firstOrNull { it.sourceText(text) })
        assertTrue(node.boundsInRoot.height >= node.size.height - 1f, "Could not reveal all of '$text'")
    }

    suspend fun capture(name: String) {
        val output = System.getenv("VENERA_SOURCE_UI_SCREENSHOTS") ?: return
        repeat(6) { advance() }
        val directory = Path.of(output)
        withContext(Dispatchers.IO) { Files.createDirectories(directory) }
        scene.render(time + 1).use { image ->
            assertNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { data ->
                Files.write(directory.resolve("$name.png"), data.bytes)
            }
        }
    }
}

private fun SemanticsNode.sourceNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.sourceNodes() }

private fun SemanticsNode.sourceText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
