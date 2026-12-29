package com.lings.venera.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.SwingWindow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lings.venera.AppContainer
import com.lings.venera.AppStartupState
import com.lings.venera.VeneraApp
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.data.FollowUpdateProgress
import com.lings.venera.data.FollowUpdatesReport
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.app_icon
import com.lings.venera.generated.resources.window_icon
import com.lings.venera.platform.DesktopPlatformServices
import com.lings.venera.ui.TrainingTour
import com.lings.venera.ui.configureDesktopTextRendering
import com.lings.venera.ui.installDesktopImageLoader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.painterResource
import java.awt.Dimension
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import javax.swing.Timer
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    configurePackagedNativeLibraries()
    if ("--headless" in args) {
        exitProcess(runBlocking { runHeadless(args.toList()) })
    }
    if (DesktopHostPlatform.current == DesktopHostPlatform.Windows) {
        // Skiko creates its own Direct3D device. Avoid a second one for the Swing host.
        if (System.getProperty("sun.java2d.d3d") == null) System.setProperty("sun.java2d.d3d", "false")
        prepareWindowsBackdrop()
    }
    // Overlap settings, SQLite and source setup with Swing/Skia window creation.
    val trainingRun = AotTrainingRun.startIfRequested()
    val platformServices = DesktopPlatformServices(args.toList(), pathsOverride = trainingRun?.paths)
    val container = AppContainer(platformServices)
    container.startInitialization()
    installDesktopImageLoader()
    launchDesktop(platformServices, container, trainingRun)
}

private fun configurePackagedNativeLibraries() {
    val resources = System.getProperty("compose.application.resources.dir") ?: return
    val directory = Path.of(resources)

    fun useLibrary(
        file: String,
        property: String,
    ) {
        if (System.getProperty(property) == null && Files.isRegularFile(directory.resolve(file))) {
            System.setProperty(property, resources)
        }
    }

    useLibrary("sqlitejdbc.dll", "org.sqlite.lib.path")
    useLibrary("jnidispatch.dll", "jna.boot.library.path")
    useLibrary("quickjs.dll", "com.dokar.quickjs.library.path")
}

@OptIn(ExperimentalComposeUiApi::class)
private fun launchDesktop(
    platformServices: DesktopPlatformServices,
    container: AppContainer,
    trainingRun: AotTrainingRun?,
) {
    application {
        var shutdownRequested by remember { mutableStateOf(false) }
        val trainingTour =
            remember(trainingRun) {
                trainingRun?.let { run ->
                    TrainingTour(
                        sampleComicDirectory = run.sampleComicDirectory,
                        report = run::report,
                        onFinished = { failure ->
                            if (failure != null) run.fail(failure)
                            shutdownRequested = true
                        },
                    )
                }
            }
        val savedWindow =
            remember(platformServices) {
                val saved = loadWindowPlacement(platformServices.paths.dataDirectory.toString())
                fitWindowPlacement(saved, screenWorkAreas())
            }
        val windowState =
            rememberWindowState(
                placement =
                    if (savedWindow?.maximized == true) {
                        WindowPlacement.Maximized
                    } else {
                        WindowPlacement.Floating
                    },
                position =
                    savedWindow
                        ?.let { value -> WindowPosition.Absolute(value.x.dp, value.y.dp) }
                        ?: WindowPosition.Aligned(Alignment.Center),
                size =
                    savedWindow
                        ?.let { value -> DpSize(value.width.dp, value.height.dp) }
                        ?: DpSize(width = 1_080.dp, height = 760.dp),
            )
        val hostPlatform = remember { DesktopHostPlatform.current }
        // Windows uses Compose's undecorated window on any JVM; Win32 supplies its backdrop.
        val macFullSizeContent = hostPlatform == DesktopHostPlatform.MacOS
        val systemBackdropController =
            remember(hostPlatform) {
                DesktopSystemBackdropController(
                    platform = hostPlatform,
                    enabled = !java.lang.Boolean.getBoolean("venera.disableSystemBackdrop"),
                )
            }
        SwingWindow(
            onCloseRequest = { shutdownRequested = true },
            state = windowState,
            title = "Venera",
            icon = painterResource(if (macFullSizeContent) Res.drawable.app_icon else Res.drawable.window_icon),
            decoration =
                if (macFullSizeContent) {
                    WindowDecoration.SystemDefault
                } else {
                    WindowDecoration.Undecorated()
                },
            transparent = !macFullSizeContent,
            init = { window ->
                window.minimumSize =
                    Dimension(minOf(500, savedWindow?.width ?: 500), minOf(600, savedWindow?.height ?: 600))
                configureDesktopTextRendering(window)
                configureMacFullSizeContent(window)
                systemBackdropController.install(window)
            },
        ) {
            DisposableEffect(window, systemBackdropController) {
                onDispose {
                    systemBackdropController.detach(window)
                }
            }
            DisposableEffect(window, platformServices) {
                var normalBounds = savedWindow?.bounds ?: window.bounds

                fun rememberFloatingBounds() {
                    if (window.isMaximized() || window.width < window.minimumSize.width ||
                        window.height < window.minimumSize.height
                    ) {
                        return
                    }
                    if (windowState.placement == WindowPlacement.Fullscreen) return
                    if (window.graphicsConfiguration?.device?.fullScreenWindow === window) return
                    normalBounds = window.bounds
                }
                val placementTimer =
                    Timer(WINDOW_PLACEMENT_DEBOUNCE_MILLIS) {
                        saveWindowPlacement(
                            dataDirectory = platformServices.paths.dataDirectory.toString(),
                            bounds = normalBounds,
                            maximized = window.isMaximized(),
                        )
                    }.apply { isRepeats = false }

                fun schedulePlacementSave() {
                    rememberFloatingBounds()
                    placementTimer.restart()
                }

                val placementListener =
                    object : ComponentAdapter() {
                        override fun componentMoved(event: ComponentEvent) {
                            schedulePlacementSave()
                        }

                        override fun componentResized(event: ComponentEvent) {
                            schedulePlacementSave()
                        }

                        override fun componentHidden(event: ComponentEvent) {
                            platformServices.notifyAppBackgrounded()
                        }
                    }
                val lifecycleListener =
                    object : WindowAdapter() {
                        override fun windowGainedFocus(event: WindowEvent) {
                            systemBackdropController.refreshAccessibility(window)
                            platformServices.notifyAppResumed()
                        }

                        override fun windowLostFocus(event: WindowEvent) {
                            if (event.oppositeWindow?.belongsTo(window) == true) return
                            platformServices.notifyAppObscured()
                        }

                        override fun windowStateChanged(event: WindowEvent) {
                            if (event.newState and Frame.ICONIFIED != 0) {
                                platformServices.notifyAppBackgrounded()
                            }
                            schedulePlacementSave()
                        }
                    }
                window.addComponentListener(placementListener)
                window.addWindowFocusListener(lifecycleListener)
                window.addWindowStateListener(lifecycleListener)
                onDispose {
                    placementTimer.stop()
                    rememberFloatingBounds()
                    saveWindowPlacement(
                        dataDirectory = platformServices.paths.dataDirectory.toString(),
                        bounds = normalBounds,
                        maximized = window.isMaximized(),
                    )
                    window.removeComponentListener(placementListener)
                    window.removeWindowFocusListener(lifecycleListener)
                    window.removeWindowStateListener(lifecycleListener)
                }
            }
            val frameWindowScope = this
            VeneraApp(
                platformServices = platformServices,
                providedContainer = container,
                shutdownRequested = shutdownRequested,
                onShutdownReady = ::exitApplication,
                onForceShutdown = ::exitApplication,
                onStartupUiReady = { ready ->
                    trainingRun?.reportStartup()
                    trainingRun?.report("Skiko renderer: ${window.renderApi}")
                    if (macFullSizeContent) {
                        AppLogger.info("Window", "macOS startup frame: ready=$ready, renderer=${window.renderApi}")
                    }
                },
                trainingTour = trainingTour,
                contentFrame = { content ->
                    frameWindowScope.DesktopWindowFrame(
                        state = windowState,
                        nativeTitleBar = macFullSizeContent,
                        systemBackdropController = systemBackdropController,
                        onCloseRequest = { shutdownRequested = true },
                        content = content,
                    )
                },
            )
        }
    }
}

private fun java.awt.Window.belongsTo(root: java.awt.Window): Boolean =
    generateSequence(this) { window -> window.owner }.any { window -> window === root }

private fun Frame.isMaximized(): Boolean = extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH

internal data class SavedWindowPlacement(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val maximized: Boolean,
) {
    val bounds: Rectangle
        get() = Rectangle(x, y, width, height)
}

private fun screenWorkAreas(): List<Rectangle> =
    runCatching {
        val environment = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val devices = listOf(environment.defaultScreenDevice) + environment.screenDevices
        devices.distinct().map { device ->
            val config = device.defaultConfiguration
            val bounds = config.bounds
            val insets = Toolkit.getDefaultToolkit().getScreenInsets(config)
            Rectangle(
                bounds.x + insets.left,
                bounds.y + insets.top,
                bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom,
            )
        }
    }.getOrDefault(emptyList())

// Use AWT logical units throughout, including negative origins on secondary
// displays. A single visible pixel does not guarantee a reachable title bar.
internal fun fitWindowPlacement(
    saved: SavedWindowPlacement?,
    workAreas: List<Rectangle>,
): SavedWindowPlacement? {
    val primary = workAreas.firstOrNull { it.width > 0 && it.height > 0 } ?: return null
    val previous = saved?.bounds
    val screen =
        previous?.let { bounds ->
            workAreas.filter { it.intersects(bounds) }.maxByOrNull {
                val overlap = it.intersection(bounds)
                overlap.width.toLong() * overlap.height
            }
        }
    val area = screen ?: primary
    val width = (saved?.width ?: 1_080).coerceAtLeast(500).coerceAtMost(area.width)
    val height = (saved?.height ?: 760).coerceAtLeast(600).coerceAtMost(area.height)
    val spareWidth = (area.width - width).coerceAtLeast(0)
    val spareHeight = (area.height - height).coerceAtLeast(0)
    return SavedWindowPlacement(
        x = previous?.takeIf { screen != null }?.x?.coerceIn(area.x, area.x + spareWidth) ?: (area.x + spareWidth / 2),
        y =
            previous?.takeIf { screen != null }?.y?.coerceIn(
                area.y,
                area.y + spareHeight,
            ) ?: (area.y + spareHeight / 2),
        width = width,
        height = height,
        maximized = saved?.maximized == true,
    )
}

private fun loadWindowPlacement(dataDirectory: String): SavedWindowPlacement? {
    val file =
        java.nio.file.Path
            .of(dataDirectory)
            .resolve(WINDOW_PLACEMENT_FILE)
    if (!Files.isRegularFile(file)) return null
    return runCatching {
        val root = Json.parseToJsonElement(Files.readString(file)).jsonObject
        SavedWindowPlacement(
            x = root.getValue("x").jsonPrimitive.intOrNull ?: error("Invalid window x position"),
            y = root.getValue("y").jsonPrimitive.intOrNull ?: error("Invalid window y position"),
            width = root.getValue("width").jsonPrimitive.intOrNull ?: error("Invalid window width"),
            height = root.getValue("height").jsonPrimitive.intOrNull ?: error("Invalid window height"),
            maximized = root["maximized"]?.jsonPrimitive?.booleanOrNull == true,
        ).takeIf { value -> value.width > 0 && value.height > 0 }
    }.onFailure { throwable ->
        AppLogger.warning("Window", "Could not restore the desktop window placement", throwable)
    }.getOrNull()
}

private fun saveWindowPlacement(
    dataDirectory: String,
    bounds: Rectangle,
    maximized: Boolean,
) {
    if (bounds.isEmpty) return
    val directory =
        java.nio.file.Path
            .of(dataDirectory)
    val target = directory.resolve(WINDOW_PLACEMENT_FILE)
    val temporary = directory.resolve("$WINDOW_PLACEMENT_FILE.tmp")
    runCatching {
        Files.createDirectories(directory)
        val encoded =
            buildJsonObject {
                put("x", JsonPrimitive(bounds.x))
                put("y", JsonPrimitive(bounds.y))
                put("width", JsonPrimitive(bounds.width))
                put("height", JsonPrimitive(bounds.height))
                put("maximized", JsonPrimitive(maximized))
            }.toString()
        Files.writeString(temporary, encoded)
        runCatching {
            Files.move(
                temporary,
                target,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }.getOrElse {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }.onFailure { throwable ->
        runCatching { Files.deleteIfExists(temporary) }.onFailure(throwable::addSuppressed)
        AppLogger.warning("Window", "Could not save the desktop window placement", throwable)
    }
}

private const val WINDOW_PLACEMENT_FILE = "window-placement.json"
private const val WINDOW_PLACEMENT_DEBOUNCE_MILLIS = 500

private suspend fun runHeadless(arguments: List<String>): Int {
    if ("--ignore-disheadless-log" in arguments) AppLogger.mutePlatformOutputForSession()
    val command =
        arguments.filterNot { argument ->
            argument == "--headless" || argument == "--ignore-disheadless-log"
        }
    val container = AppContainer(DesktopPlatformServices())
    return try {
        container.initialize()
        val failed = container.startupState.value as? AppStartupState.Failed
        if (failed != null) {
            printCli("error", failed.message)
            return 1
        }
        container.sourcesReady.first { ready -> ready }
        when (command.firstOrNull()) {
            "webdav" -> {
                runWebDav(container, command.drop(1))
            }

            "updatescript" -> {
                runSourceUpdates(container, command.drop(1))
            }

            "updatesubscribe" -> {
                runSubscriptionUpdates(container, command.drop(1))
            }

            null -> {
                printCli("error", "No command provided for headless mode.")
                1
            }

            else -> {
                printCli("error", "Unknown command: ${command.first()}")
                1
            }
        }
    } catch (throwable: Throwable) {
        printCli("error", throwable.message ?: "Command failed")
        1
    } finally {
        container.close()
    }
}

private suspend fun runWebDav(
    container: AppContainer,
    arguments: List<String>,
): Int {
    val direction = arguments.firstOrNull()
    if (direction !in setOf("up", "down")) {
        printCli("error", "Invalid webdav command. Use \"up\" or \"down\".")
        return 1
    }
    printCli(
        "running",
        if (direction == "up") "Uploading WebDAV data..." else "Downloading WebDAV data...",
    )
    if (container.settingsStore.settings.value.webdav
            .firstOrNull()
            .isNullOrBlank()
    ) {
        printCli("error", "Data sync WebDAV is not configured in the application")
        return 1
    }
    val result =
        when (direction) {
            "up" -> {
                container.dataSyncService.upload()
            }

            "down" -> {
                container.dataSyncService.download()
            }

            else -> {
                error("The WebDAV direction was validated before synchronization")
            }
        }
    return result.printResult(
        if (direction == "up") {
            "Upload complete."
        } else {
            "Download complete."
        },
    )
}

private suspend fun runSourceUpdates(
    container: AppContainer,
    arguments: List<String>,
): Int {
    if (arguments.firstOrNull() != "all") {
        printCli("error", "Invalid updatescript command. Use \"all\".")
        return 1
    }
    printCli("running", "Checking for comic source script updates...")
    when (val index = container.sourceService.loadIndex(container.settingsStore.settings.value.comicSourceListUrl)) {
        is AppResult.Failure -> return index.printResult("")
        is AppResult.Success -> Unit
    }
    val updates =
        container.sourceService.availableUpdates.value.keys
            .toList()
    if (updates.isEmpty()) {
        printCli("success", "No updates found.")
        return 0
    }
    var updated = 0
    var failed = 0
    printCli(
        "running",
        "Updating all comic source scripts...",
        buildJsonObject {
            put("total", JsonPrimitive(updates.size))
            put("current", JsonPrimitive(0))
            put("updated", JsonPrimitive(0))
            put("errors", JsonPrimitive(0))
        },
    )
    updates.forEachIndexed { index, sourceKey ->
        val source =
            container.sourceService.sources.value
                .firstOrNull { value -> value.key == sourceKey }
        when (val result = container.sourceService.update(sourceKey)) {
            is AppResult.Success -> {
                updated++
                printCli(
                    "running",
                    "Progress",
                    sourceUpdateProgress(index + 1, updates.size, sourceKey, source),
                )
            }

            is AppResult.Failure -> {
                failed++
                printCli(
                    "running",
                    "ProgressError",
                    sourceUpdateProgress(index + 1, updates.size, sourceKey, source, result.message),
                )
            }
        }
    }
    printCli(
        "success",
        "All scripts updated.",
        buildJsonObject {
            put("total", JsonPrimitive(updates.size))
            put("updated", JsonPrimitive(updated))
            put("errors", JsonPrimitive(failed))
        },
    )
    return 0
}

private fun sourceUpdateProgress(
    current: Int,
    total: Int,
    sourceKey: String,
    source: com.lings.venera.model.ComicSourceInfo?,
    error: String? = null,
): JsonElement =
    buildJsonObject {
        put("current", JsonPrimitive(current))
        put("total", JsonPrimitive(total))
        put(
            "source",
            buildJsonObject {
                put("key", JsonPrimitive(sourceKey))
                put("name", JsonPrimitive(source?.name.orEmpty()))
                put("version", JsonPrimitive(source?.version.orEmpty()))
                put("url", JsonPrimitive(source?.updateUrl.orEmpty()))
            },
        )
        error?.let { value -> put("error", JsonPrimitive(value)) }
    }

private suspend fun runSubscriptionUpdates(
    container: AppContainer,
    arguments: List<String>,
): Int {
    printCli("running", "Updating subscribed comics...")
    val progress: (FollowUpdateProgress) -> Unit = ::printFollowProgress
    val result =
        if (arguments.firstOrNull() == "--update-comic-by-id-type") {
            val comicId = arguments.getOrNull(1)
            val sourceKey = arguments.getOrNull(2)
            if (comicId == null || sourceKey == null) {
                printCli(
                    "error",
                    "Missing arguments for --update-comic-by-id-type. " +
                        "Expected: --update-comic-by-id-type <id> <type>",
                )
                return 1
            }
            container.followUpdatesService.checkOne(comicId, sourceKey, progress)
        } else {
            container.followUpdatesService.checkNow(onProgress = progress)
        }
    return when (result) {
        is AppResult.Success -> {
            printFollowReport(result.value)
            printCli(
                if (result.value.failed == 0) "success" else "error",
                "Updated comics list.",
                updatedComics(container),
            )
            if (result.value.failed == 0) 0 else 1
        }

        is AppResult.Failure -> {
            result.printResult("")
        }
    }
}

private fun printFollowProgress(progress: FollowUpdateProgress) {
    printCli(
        "running",
        if (progress.error == null) "Progress" else "ProgressError",
        buildJsonObject {
            put("current", JsonPrimitive(progress.current))
            put("total", JsonPrimitive(progress.total))
            put("comic", progress.comic.toCliJson())
            progress.error?.let { error -> put("error", JsonPrimitive(error)) }
        },
    )
}

private fun updatedComics(container: AppContainer): JsonArray {
    val folder = container.settingsStore.settings.value.followUpdatesFolder ?: return JsonArray(emptyList())
    return buildJsonArray {
        container.database.favorites
            .allNow(folder)
            .filter { item -> item.hasNewUpdate }
            .forEach { item -> add(item.toCliJson()) }
    }
}

private fun com.lings.venera.model.FavoriteItem.toCliJson(): JsonElement =
    buildJsonObject {
        put("id", JsonPrimitive(comicId))
        put("name", JsonPrimitive(title))
        put("coverUrl", JsonPrimitive(cover))
        put("author", JsonPrimitive(author.orEmpty()))
        put("type", JsonPrimitive(sourceKey))
        put("updateTime", JsonPrimitive(lastUpdateTime.orEmpty()))
        put("tags", buildJsonArray { tags.forEach { tag -> add(JsonPrimitive(tag)) } })
    }

private fun printFollowReport(report: FollowUpdatesReport) {
    printCli(
        "running",
        "Update check complete.",
        buildJsonObject {
            put("total", JsonPrimitive(report.checked))
            put("updated", JsonPrimitive(report.updated))
            put("errors", JsonPrimitive(report.failed))
        },
    )
}

private fun <T> AppResult<T>.printResult(successMessage: String): Int =
    when (this) {
        is AppResult.Success -> {
            printCli("success", successMessage)
            0
        }

        is AppResult.Failure -> {
            printCli("error", message)
            1
        }
    }

private fun printCli(
    status: String,
    message: String,
    data: JsonElement? = null,
) {
    val value =
        buildJsonObject {
            put("status", JsonPrimitive(status))
            put("message", JsonPrimitive(message))
            if (data != null) put("data", data)
        }
    println("[CLI PRINT] $value")
}
