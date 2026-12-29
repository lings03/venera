package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.lings.venera.AppContainer
import com.lings.venera.i18n.LocalContentLocalization
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.source.TestPlatformServices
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
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** Exercises validation and saving against the text currently displayed by the settings fields. */
class SettingsDraftFieldsUiTest {
    @Test
    fun pinFieldsFilterPastedTextAndRequireMatchingDigits() =
        runBlocking {
            withPageScene({ container -> AppLockPage(container, onBack = {}) }) { scene, container ->
                val fields = scene.passwordFields()
                assertEquals(2, fields.size)
                val pin = assertNotNull(fields[0].config[SemanticsActions.SetText].action)
                val confirm = assertNotNull(fields[1].config[SemanticsActions.SetText].action)
                assertTrue(pin(AnnotatedString("12 34-567890123")))
                assertTrue(confirm(AnnotatedString("1234")))
                scene.advanceFrames(3)
                assertFalse(scene.buttonEnabled("Set PIN and enable"))
                assertTrue(confirm(AnnotatedString("123456789012")))
                scene.clickButton("Set PIN and enable")
                scene.await("PIN saved") { container.settingsStore.settings.value.authorizationRequired }
                assertTrue(container.authStore.verifyPin("123456789012"))
            }
        }

    @Test
    fun webDavTestConnectionUsesTheAddressEditedAfterAFailedAttempt() =
        runBlocking {
            val requests = CopyOnWriteArrayList<String>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val path = exchange.requestURI.path
                requests += path
                exchange.sendResponseHeaders(if (path.startsWith("/right/")) 207 else 500, -1)
                exchange.close()
            }
            server.start()
            val base = "http://127.0.0.1:${server.address.port}"
            try {
                withPageScene({ container -> BackupPage(container, onBack = {}, navigate = {}) }) { scene, _ ->
                    scene.setTopField("$base/wrong")
                    scene.clickButton(TEST_CONNECTION)
                    scene.await("first request") { requests.size == 1 }
                    scene.await("first attempt to finish") { scene.buttonEnabled(TEST_CONNECTION) }

                    scene.setTopField("$base/right")
                    scene.clickButton(TEST_CONNECTION)
                    scene.await("second request") { requests.size == 2 }

                    assertEquals(listOf("/wrong/venera/", "/right/venera/"), requests.toList())
                }
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun networkSettingsSaveUsesTheProxyEditedAfterAnEarlierSave() =
        runBlocking {
            withPageScene({ container -> NetworkSettingsPage(container, onBack = {}, onOpenRepositories = {}) }) {
                scene,
                container,
                ->
                for (proxy in listOf("127.0.0.1:1111", "127.0.0.1:2222")) {
                    scene.setTopField(proxy)
                    scene.clickButton(SAVE)
                    scene.await("saved proxy '$proxy'") { container.settingsStore.settings.value.proxy == proxy }
                }
            }
        }
}

private const val TEST_CONNECTION = "Test Connection"
private const val SAVE = "Save"

private suspend fun withPageScene(
    content: @Composable (AppContainer) -> Unit,
    block: suspend (PageScene, AppContainer) -> Unit,
) {
    val root =
        withContext(Dispatchers.IO) { Files.createTempDirectory("venera-settings-drafts-").toFile().toOkioPath() }
    val container = AppContainer(TestPlatformServices(root))
    val originalLocale = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
        container.settingsStore.load()
        container.settingsStore.update { it.copy(language = "en", checkUpdateOnStart = false) }
        container.implicitDataStore.load()
        container.implicitDataStore.put("lastCheckUpdate", JsonPrimitive(System.currentTimeMillis()))
        container.initialize()
        withTimeout(20_000.milliseconds) { container.sourcesReady.first { it } }
        withContext(Dispatchers.Swing) {
            val sceneJob = SupervisorJob()
            val navigationOwner =
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher = NavigationEventDispatcher()
                }
            val imageScene =
                ImageComposeScene(
                    width = 600,
                    height = 1400,
                    density = Density(1F),
                    coroutineContext = Dispatchers.Swing + sceneJob,
                ) {
                    CompositionLocalProvider(
                        LocalAppContainer provides container,
                        LocalContentLocalization provides container.contentLocalization,
                        LocalVisualEffectsEnabled provides false,
                        LocalResourceLocale provides "en_US",
                        LocalNavigationEventDispatcherOwner provides navigationOwner,
                    ) {
                        MiuixTheme(
                            controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light),
                            textStyles = defaultTextStyles(),
                        ) {
                            AppUiHost { content(container) }
                        }
                    }
                }
            try {
                val scene = PageScene(imageScene)
                scene.advanceFrames(12)
                block(scene, container)
            } finally {
                withContext(NonCancellable) {
                    try {
                        imageScene.close()
                    } finally {
                        sceneJob.cancelAndJoin()
                        navigationOwner.navigationEventDispatcher.dispose()
                    }
                }
            }
        }
    } finally {
        withContext(NonCancellable) {
            try {
                container.close()
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
                Locale.setDefault(originalLocale)
            }
        }
    }
}

private class PageScene(
    private val scene: ImageComposeScene,
) {
    private var frameTimeNanos = 0L

    suspend fun advanceFrames(count: Int) {
        repeat(count) {
            frameTimeNanos += 16_666_667L
            scene.render(frameTimeNanos).close()
            yield()
        }
    }

    suspend fun await(description: String, condition: () -> Boolean) {
        try {
            withTimeout(20_000.milliseconds) {
                while (true) {
                    advanceFrames(2)
                    if (condition()) return@withTimeout
                    delay(5.milliseconds)
                }
            }
        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("Timed out waiting for $description", failure)
        }
    }

    private fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.descendants() }

    fun passwordFields(): List<SemanticsNode> =
        nodes()
            .filter { it.config.getOrNull(SemanticsProperties.Password) != null }
            .sortedBy { it.boundsInRoot.top }

    private fun topField(): SemanticsNode =
        nodes()
            .filter { it.config.getOrNull(SemanticsActions.SetText) != null }
            .minBy { it.boundsInRoot.top }

    private fun button(label: String): SemanticsNode? =
        nodes()
            .filter { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.descendants().any {
                        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
                    }
            }.minByOrNull { it.boundsInRoot.top }

    fun buttonEnabled(label: String): Boolean =
        button(label)?.let { it.config.getOrNull(SemanticsProperties.Disabled) == null } == true

    suspend fun setTopField(text: String) {
        val setText = assertNotNull(topField().config.getOrNull(SemanticsActions.SetText)?.action)
        assertTrue(setText(AnnotatedString(text)))
        await("field text '$text'") { topField().config.getOrNull(SemanticsProperties.EditableText)?.text == text }
    }

    suspend fun clickButton(label: String) {
        await("enabled '$label' button") { buttonEnabled(label) }
        val click = assertNotNull(button(label)?.config?.getOrNull(SemanticsActions.OnClick)?.action)
        assertTrue(click())
        advanceFrames(3)
    }
}

private fun SemanticsNode.descendants(): List<SemanticsNode> =
    buildList {
        add(this@descendants)
        children.forEach { addAll(it.descendants()) }
    }
