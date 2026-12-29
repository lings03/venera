package com.lings.venera.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppLogger
import com.lings.venera.core.runCleanup
import com.lings.venera.data.VeneraDatabaseSchema
import dev.datlag.kcef.KCEF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import oshi.SystemInfo
import java.awt.Desktop
import java.awt.KeyboardFocusManager
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.Locale
import java.util.Properties
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

class DesktopPlatformServices(
    initialLinks: List<String> = emptyList(),
    /** Replaces the per-user data and cache directories, e.g. for the AOT training run's throwaway data. */
    pathsOverride: AppPaths? = null,
) : PlatformServices {
    private val systemJavaLocale = Locale.getDefault()
    private val fileSystem = FileSystem.SYSTEM
    private val osName = System.getProperty("os.name").lowercase()
    private val webViewMutex = Mutex()
    private val mutableWebViewRuntimeState = MutableStateFlow<WebViewRuntimeState>(WebViewRuntimeState.Idle)
    private val mutableAppResumedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutableAppObscuredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutableAppBackgroundedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val systemInfo by lazy { SystemInfo() }
    private val batteryLock = Any()
    private var cachedBatteryLevel: Int? = null
    private var batteryCheckedAt = 0L
    private var webViewRuntimeStarted = false
    private var fullScreenWindow: Window? = null
    private var windowedBounds: Rectangle? = null

    override val platform: AppPlatform =
        if (osName.contains("mac")) {
            AppPlatform.MacOS
        } else {
            AppPlatform.Windows
        }

    override val paths: AppPaths = pathsOverride ?: createPaths(platform)

    override val databasePath: Path = paths.dataDirectory / "venera.db"

    override val versionName: String = System.getProperty("venera.versionName").orEmpty()

    override val systemLocale: String = systemJavaLocale.toAppLocaleValue()

    override val batteryLevel: Int?
        get() =
            synchronized(batteryLock) {
                val now = System.currentTimeMillis()
                if (now - batteryCheckedAt < BATTERY_CACHE_MILLIS) return@synchronized cachedBatteryLevel
                batteryCheckedAt = now
                cachedBatteryLevel =
                    runCatching {
                        systemInfo.hardware.powerSources
                            .filter { source ->
                                hasDesktopBattery(source.maxCapacity, source.designCapacity)
                            }.maxByOrNull { source -> source.remainingCapacityPercent }
                            ?.remainingCapacityPercent
                            ?.times(100.0)
                            ?.toInt()
                            ?.coerceIn(0, 100)
                    }.onFailure { throwable ->
                        AppLogger.warning("Battery", "Could not read the desktop battery level", throwable)
                    }.getOrNull()
                cachedBatteryLevel
            }

    override val incomingLinks = initialLinks.asFlow()
    override val volumeKeyEvents = emptyFlow<VolumeKeyEvent>()
    override val appResumedEvents = mutableAppResumedEvents.asSharedFlow()
    override val appObscuredEvents = mutableAppObscuredEvents.asSharedFlow()
    override val appBackgroundedEvents = mutableAppBackgroundedEvents.asSharedFlow()
    override val webViewRuntimeState = mutableWebViewRuntimeState.asStateFlow()

    override fun applyAppLanguage(language: String) {
        Locale.setDefault(language.requestedLocale(systemJavaLocale))
    }

    fun notifyAppResumed() {
        mutableAppResumedEvents.tryEmit(Unit)
    }

    fun notifyAppObscured() {
        mutableAppObscuredEvents.tryEmit(Unit)
    }

    fun notifyAppBackgrounded() {
        mutableAppBackgroundedEvents.tryEmit(Unit)
    }

    override fun createDatabaseDriver(): SqlDriver {
        fileSystem.createDirectories(paths.dataDirectory)
        return JdbcSqliteDriver(
            url = "jdbc:sqlite:$databasePath",
            properties = Properties(),
            schema = VeneraDatabaseSchema,
        )
    }

    override suspend fun pickFiles(
        filters: List<FilePickerFilter>,
        allowMultiple: Boolean,
    ): List<PickedFile> =
        withContext(Dispatchers.Swing) {
            val chooser =
                JFileChooser().apply {
                    isMultiSelectionEnabled = allowMultiple
                    fileSelectionMode = JFileChooser.FILES_ONLY
                    filters.forEach { filter ->
                        if (filter.extensions.isNotEmpty()) {
                            addChoosableFileFilter(
                                FileNameExtensionFilter(
                                    filter.description,
                                    *filter.extensions.map { it.removePrefix(".") }.toTypedArray(),
                                ),
                            )
                        }
                    }
                }
            if (chooser.showOpenDialog(activeDialogParent()) != JFileChooser.APPROVE_OPTION) {
                return@withContext emptyList()
            }
            val files =
                if (allowMultiple) {
                    chooser.selectedFiles.toList()
                } else {
                    listOf(chooser.selectedFile)
                }
            files.map { file -> PickedFile(name = file.name, path = file.toOkioPath()) }
        }

    override suspend fun pickDirectory(): Path? =
        withContext(Dispatchers.Swing) {
            val chooser =
                JFileChooser().apply {
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                }
            if (chooser.showOpenDialog(activeDialogParent()) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile.toOkioPath()
            } else {
                null
            }
        }

    override suspend fun saveFile(
        suggestedName: String,
        bytes: ByteArray,
        filter: FilePickerFilter?,
    ): String? {
        val path =
            withContext(Dispatchers.Swing) {
                val chooser =
                    JFileChooser().apply {
                        selectedFile = File(suggestedName)
                        if (filter != null && filter.extensions.isNotEmpty()) {
                            fileFilter =
                                FileNameExtensionFilter(
                                    filter.description,
                                    *filter.extensions.map { it.removePrefix(".") }.toTypedArray(),
                                )
                        }
                    }
                if (chooser.showSaveDialog(activeDialogParent()) != JFileChooser.APPROVE_OPTION) {
                    return@withContext null
                }
                chooser.selectedFile.toOkioPath()
            } ?: return null
        return withContext(Dispatchers.IO) {
            val temporary = path.parent!! / ".${path.name}.${System.nanoTime()}.part"
            runCatching {
                fileSystem.write(temporary) { write(bytes) }
                try {
                    Files.move(
                        temporary.toFile().toPath(),
                        path.toFile().toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(
                        temporary.toFile().toPath(),
                        path.toFile().toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                }
                path.toString()
            }.onFailure { throwable ->
                throwable.runCleanup { fileSystem.delete(temporary) }
                AppLogger.warning("Export", "Could not save the selected file", throwable)
            }.getOrNull()
        }
    }

    override suspend fun readClipboardText(): String? =
        runCatching {
            Toolkit
                .getDefaultToolkit()
                .systemClipboard
                .getData(DataFlavor.stringFlavor) as? String
        }.getOrNull()

    override suspend fun writeClipboardText(text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }

    override suspend fun writeClipboardImage(path: Path): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val image = decodeClipboardImage(fileSystem.read(path) { readByteArray() })
                val transferable =
                    object : Transferable {
                        override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)

                        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
                            flavor == DataFlavor.imageFlavor

                        override fun getTransferData(flavor: DataFlavor): Any {
                            require(isDataFlavorSupported(flavor)) { "Unsupported clipboard format" }
                            return image
                        }
                    }
                Toolkit.getDefaultToolkit().systemClipboard.setContents(transferable, null)
                true
            }.onFailure { throwable ->
                AppLogger.warning("Clipboard", "Failed to copy an image", throwable)
            }.getOrDefault(false)
        }

    override fun openUrl(url: String): Boolean =
        runCatching {
            Desktop.getDesktop().browse(java.net.URI(url))
            true
        }.getOrDefault(false)

    override fun openPath(path: Path): Boolean =
        runCatching {
            Desktop.getDesktop().open(path.toFile())
            true
        }.getOrDefault(false)

    override fun shareText(text: String): Boolean =
        runCatching {
            writeClipboardTextBlocking(text)
            true
        }.getOrDefault(false)

    override fun shareFile(path: Path, mimeType: String?): Boolean =
        runCatching {
            Desktop.getDesktop().open(path.toFile())
            true
        }.getOrDefault(false)

    override suspend fun authenticate(reason: String): AuthenticationResult =
        withContext(Dispatchers.IO) {
            val command =
                when (platform) {
                    AppPlatform.Windows -> windowsAuthenticationCommand(reason)
                    AppPlatform.MacOS -> macOsAuthenticationCommand(reason)
                    AppPlatform.Android -> return@withContext AuthenticationResult.Unavailable
                }
            runCatching {
                val process = ProcessBuilder(command).redirectErrorStream(true).start()
                val cancellation =
                    currentCoroutineContext().job.invokeOnCompletion { cause ->
                        if (cause != null && process.isAlive) process.destroyForcibly()
                    }
                try {
                    val output = process.inputStream.bufferedReader().use { reader -> reader.readText() }
                    process.waitFor()
                    when {
                        AUTH_SUCCESS_TOKEN in output -> AuthenticationResult.Success
                        AUTH_FAILED_TOKEN in output -> AuthenticationResult.Failed
                        else -> AuthenticationResult.Unavailable
                    }
                } finally {
                    cancellation.dispose()
                    if (process.isAlive) process.destroyForcibly()
                }
            }.onFailure { throwable ->
                AppLogger.warning("Auth", "System authentication is unavailable", throwable)
            }.getOrDefault(AuthenticationResult.Unavailable)
        }

    override fun setKeepScreenOn(enabled: Boolean) = Unit

    override fun setVolumeKeyHandlingEnabled(enabled: Boolean) = Unit

    override fun toggleFullScreen(): Boolean =
        runCatching {
            val current =
                fullScreenWindow
                    ?: KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
                    ?: Window.getWindows().firstOrNull(Window::isVisible)
                    ?: return@runCatching false
            val device = current.graphicsConfiguration.device
            if (device.fullScreenWindow === current) {
                device.fullScreenWindow = null
                windowedBounds?.let { bounds -> current.bounds = bounds }
                fullScreenWindow = null
                windowedBounds = null
            } else {
                windowedBounds = current.bounds
                fullScreenWindow = current
                device.fullScreenWindow = current
            }
            true
        }.onFailure { throwable ->
            AppLogger.warning("Window", "Failed to toggle full screen", throwable)
        }.getOrDefault(false)

    override suspend fun prepareWebViewRuntime() {
        webViewMutex.withLock {
            if (mutableWebViewRuntimeState.value == WebViewRuntimeState.Ready) return
            webViewRuntimeStarted = true
            mutableWebViewRuntimeState.value = WebViewRuntimeState.Preparing()
            var failure: Throwable? = null
            var restartRequired = false
            runCatching {
                withContext(Dispatchers.IO) {
                    KCEF.init(
                        builder = {
                            installDir((paths.dataDirectory / "kcef-bundle").toFile())
                            download {
                                github()
                                transformHttpResponse(::resolveJcefDownload)
                            }
                            progress {
                                onDownloading { progress ->
                                    mutableWebViewRuntimeState.value =
                                        WebViewRuntimeState.Preparing(progress.coerceAtLeast(0F))
                                }
                            }
                            settings {
                                cachePath = (paths.cacheDirectory / "webview").toFile().absolutePath
                            }
                        },
                        onError = { throwable -> failure = throwable },
                        onRestartRequired = { restartRequired = true },
                    )
                }
            }.onFailure { throwable -> failure = throwable }

            val throwable = failure
            mutableWebViewRuntimeState.value =
                if (throwable == null && !restartRequired) {
                    WebViewRuntimeState.Ready
                } else {
                    if (throwable != null) {
                        AppLogger.warning("WebView", "Failed to initialize the desktop browser runtime", throwable)
                    }
                    WebViewRuntimeState.Failed(
                        message = throwable?.message ?: "The browser runtime must be restarted after installation",
                        restartRequired = restartRequired,
                    )
                }
        }
    }

    override fun close() {
        fullScreenWindow?.let { window ->
            runCatching { window.graphicsConfiguration.device.fullScreenWindow = null }.onFailure { throwable ->
                AppLogger.warning("Window", "Failed to leave full screen", throwable)
            }
        }
        if (webViewRuntimeStarted) {
            runCatching { KCEF.disposeBlocking() }
                .onFailure { throwable ->
                    AppLogger.warning("WebView", "Failed to dispose the desktop browser runtime", throwable)
                }
        }
    }

    private fun writeClipboardTextBlocking(text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}

private fun windowsAuthenticationCommand(reason: String): List<String> {
    val reasonBase64 = Base64.getEncoder().encodeToString(reason.encodeToByteArray())
    val script =
        $$"""
        $ErrorActionPreference = 'Stop'
        $ProgressPreference = 'SilentlyContinue'
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        function Await-WinRt($operation, $resultType) {
            $method = [System.WindowsRuntimeSystemExtensions].GetMethods() |
                Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 } |
                Select-Object -First 1
            $task = $method.MakeGenericMethod($resultType).Invoke($null, @($operation))
            $task.Wait()
            return $task.Result
        }
        $verifier = [Windows.Security.Credentials.UI.UserConsentVerifier,Windows.Security.Credentials.UI,ContentType=WindowsRuntime]
        $availabilityType = [Windows.Security.Credentials.UI.UserConsentVerifierAvailability,Windows.Security.Credentials.UI,ContentType=WindowsRuntime]
        $availability = Await-WinRt ($verifier::CheckAvailabilityAsync()) $availabilityType
        if ($availability.ToString() -ne 'Available') {
            Write-Output 'VENERA_AUTH:Unavailable'
            exit 3
        }
        $reason = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('$$reasonBase64'))
        $resultType = [Windows.Security.Credentials.UI.UserConsentVerificationResult,Windows.Security.Credentials.UI,ContentType=WindowsRuntime]
        $result = Await-WinRt ($verifier::RequestVerificationAsync($reason)) $resultType
        if ($result.ToString() -eq 'Verified') {
            Write-Output 'VENERA_AUTH:Verified'
            exit 0
        }
        if ($result.ToString() -eq 'Canceled') {
            Write-Output 'VENERA_AUTH:Failed'
            exit 2
        }
        Write-Output 'VENERA_AUTH:Unavailable'
        exit 3
        """.trimIndent()
    return listOf(
        "powershell.exe",
        "-NoLogo",
        "-NoProfile",
        "-NonInteractive",
        "-WindowStyle",
        "Hidden",
        "-Command",
        script,
    )
}

private fun macOsAuthenticationCommand(reason: String): List<String> {
    val reasonBase64 = Base64.getEncoder().encodeToString(reason.encodeToByteArray())
    val script =
        """
        ObjC.import('Foundation');
        ObjC.import('LocalAuthentication');
        const data = $.NSData.alloc.initWithBase64EncodedStringOptions('$reasonBase64', 0);
        const reason = $.NSString.alloc.initWithDataEncoding(data, $.NSUTF8StringEncoding);
        const context = $.LAContext.alloc.init;
        const error = Ref();
        if (!context.canEvaluatePolicyError($.LAPolicyDeviceOwnerAuthentication, error)) {
            console.log('VENERA_AUTH:Unavailable');
        } else {
            let completed = false;
            let verified = false;
            context.evaluatePolicyLocalizedReasonReply(
                $.LAPolicyDeviceOwnerAuthentication,
                reason,
                (success, authError) => {
                    verified = success;
                    completed = true;
                }
            );
            while (!completed) {
                $.NSRunLoop.currentRunLoop.runUntilDate(
                    $.NSDate.dateWithTimeIntervalSinceNow(0.1)
                );
            }
            console.log(verified ? 'VENERA_AUTH:Verified' : 'VENERA_AUTH:Failed');
        }
        """.trimIndent()
    return listOf("osascript", "-l", "JavaScript", "-e", script)
}

private const val AUTH_SUCCESS_TOKEN = "VENERA_AUTH:Verified"
private const val AUTH_FAILED_TOKEN = "VENERA_AUTH:Failed"
private const val BATTERY_CACHE_MILLIS = 60_000L

internal fun hasDesktopBattery(
    maxCapacity: Int,
    designCapacity: Int,
): Boolean = maxCapacity > 1 || designCapacity > 1

private fun String.requestedLocale(systemLocale: Locale): Locale =
    when (replace('_', '-').lowercase()) {
        "zh-cn", "zh-hans" -> Locale.SIMPLIFIED_CHINESE
        "zh-tw", "zh-hant", "zh-hk", "zh-mo" -> Locale.TRADITIONAL_CHINESE
        "en", "en-us" -> Locale.US
        else -> systemLocale.normalizedResourceLocale()
    }

private fun Locale.normalizedResourceLocale(): Locale =
    when {
        language != "zh" -> {
            this
        }

        script.equals("Hant", ignoreCase = true) || country in setOf("TW", "HK", "MO") -> {
            Locale.TRADITIONAL_CHINESE
        }

        else -> {
            Locale.SIMPLIFIED_CHINESE
        }
    }

private fun Locale.toAppLocaleValue(): String =
    listOf(language, country).filter(String::isNotBlank).joinToString("_")

private fun activeDialogParent(): java.awt.Component? =
    KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
        ?: Window.getWindows().firstOrNull(Window::isVisible)

private fun createPaths(platform: AppPlatform): AppPaths {
    val userHome = System.getProperty("user.home").toPath()
    return when (platform) {
        AppPlatform.MacOS -> {
            val applicationSupport = userHome / "Library" / "Application Support"
            val caches = userHome / "Library" / "Caches"
            AppPaths(
                dataDirectory = applicationSupport / "com.lings.venera",
                cacheDirectory = caches / "com.lings.venera",
                legacyDataDirectories =
                    listOf(
                        applicationSupport / "io.github.haukuen.venera",
                        applicationSupport / "venera",
                        applicationSupport / "Venera",
                    ),
            )
        }

        else -> {
            val appData =
                (
                    System.getenv("APPDATA") ?: (userHome / "AppData" / "Roaming").toString()
                ).toPath()
            val localAppData =
                (
                    System.getenv("LOCALAPPDATA") ?: (userHome / "AppData" / "Local").toString()
                ).toPath()
            AppPaths(
                dataDirectory = appData / "Venera",
                cacheDirectory = localAppData / "Venera" / "cache",
                legacyDataDirectories =
                    listOf(
                        appData / "io.github.haukuen" / "venera",
                        appData / "io.github.haukuen.venera",
                        appData / "com.lings.venera",
                        appData / "venera",
                    ),
            )
        }
    }
}
