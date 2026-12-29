package com.lings.venera.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.LocaleList
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.lings.venera.core.AppLogger
import com.lings.venera.core.runCleanup
import com.lings.venera.data.FollowUpdatesTaskState
import com.lings.venera.data.VeneraDatabaseSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

class AndroidPlatformServices(
    initialActivity: FragmentActivity,
) : PlatformServices {
    private val appContext = initialActivity.applicationContext
    private var attachedActivity: FragmentActivity? = initialActivity
    private val activity: FragmentActivity
        get() = checkNotNull(attachedActivity) { "No Android activity is attached" }

    private val systemLocaleList = LocaleList.getDefault()
    private val systemJavaLocale = systemLocaleList[0]
    private val fileSystem = FileSystem.SYSTEM
    private val pendingOpen = AtomicReference<((List<Uri>) -> Unit)?>(null)
    private val pendingDirectory = AtomicReference<((Uri?) -> Unit)?>(null)
    private val pendingCreate = AtomicReference<((Uri?) -> Unit)?>(null)
    private val pendingNotificationPermission = AtomicReference<((Boolean) -> Unit)?>(null)
    private val pendingStoragePermission = AtomicReference<((Boolean) -> Unit)?>(null)
    private val mutableIncomingLinks = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4)
    private val mutableVolumeKeyEvents = MutableSharedFlow<VolumeKeyEvent>(extraBufferCapacity = 4)
    private val mutableAppResumedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutableAppObscuredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutableAppBackgroundedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val lifecycleObserver =
        LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    mutableAppObscuredEvents.tryEmit(Unit)
                }

                Lifecycle.Event.ON_STOP -> {
                    if (!hasPendingPlatformDialog()) mutableAppBackgroundedEvents.tryEmit(Unit)
                }

                Lifecycle.Event.ON_RESUME -> {
                    mutableAppResumedEvents.tryEmit(Unit)
                }

                else -> {}
            }
        }

    @Volatile
    private var volumeKeyHandlingEnabled = false

    @Volatile
    private var fullScreen = false

    private var openDocumentsLauncher: ActivityResultLauncher<Array<String>>? = null
    private var openDirectoryLauncher: ActivityResultLauncher<Uri?>? = null
    private var createDocumentLauncher: ActivityResultLauncher<Intent>? = null
    private var notificationPermissionLauncher: ActivityResultLauncher<String>? = null
    private var legacyStoragePermissionLauncher: ActivityResultLauncher<Array<String>>? = null
    private var allFilesAccessLauncher: ActivityResultLauncher<Intent>? = null

    /** Reconnect activity-only APIs while application-owned work keeps its original container. */
    fun attach(next: FragmentActivity) {
        if (attachedActivity === next && openDocumentsLauncher != null) return
        attachedActivity?.takeIf { it !== next }?.let(::detach)
        attachedActivity = next
        openDocumentsLauncher =
            activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                pendingOpen.getAndSet(null)?.invoke(uris)
            }

        openDirectoryLauncher =
            activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                pendingDirectory.getAndSet(null)?.invoke(uri)
            }

        createDocumentLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                pendingCreate.getAndSet(null)?.invoke(result.data?.data)
            }

        notificationPermissionLauncher =
            activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                pendingNotificationPermission.getAndSet(null)?.invoke(granted)
            }

        legacyStoragePermissionLauncher =
            activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
                pendingStoragePermission.getAndSet(null)?.invoke(
                    grants.isNotEmpty() && grants.values.all { granted -> granted },
                )
            }

        allFilesAccessLauncher =
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                pendingStoragePermission.getAndSet(null)?.invoke(hasBroadStorageAccess())
            }

        next.lifecycle.addObserver(lifecycleObserver)
        requestHighRefreshRate()
    }

    fun detach(previous: FragmentActivity) {
        if (attachedActivity !== previous) return
        previous.lifecycle.removeObserver(lifecycleObserver)
        openDocumentsLauncher?.unregister()
        openDocumentsLauncher = null
        openDirectoryLauncher?.unregister()
        openDirectoryLauncher = null
        createDocumentLauncher?.unregister()
        createDocumentLauncher = null
        notificationPermissionLauncher?.unregister()
        notificationPermissionLauncher = null
        legacyStoragePermissionLauncher?.unregister()
        legacyStoragePermissionLauncher = null
        allFilesAccessLauncher?.unregister()
        allFilesAccessLauncher = null
        attachedActivity = null
        pendingOpen.getAndSet(null)?.invoke(emptyList())
        pendingDirectory.getAndSet(null)?.invoke(null)
        pendingCreate.getAndSet(null)?.invoke(null)
        pendingNotificationPermission.getAndSet(null)?.invoke(false)
        pendingStoragePermission.getAndSet(null)?.invoke(false)
    }

    override val platform = AppPlatform.Android

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    override val supportsDynamicColors: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @get:SuppressLint("InlinedApi")
    override val dynamicColorSeed: Int?
        get() =
            if (!supportsDynamicColors) {
                null
            } else {
                runCatching {
                    ContextCompat.getColor(appContext, android.R.color.system_accent1_500)
                }.onFailure { throwable ->
                    AppLogger.warning("Theme", "Failed to read the system dynamic color seed", throwable)
                }.getOrNull()
            }

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    override val supportsBlurEffects: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override val supportsPredictiveBack: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    override val paths: AppPaths =
        AppPaths(
            dataDirectory = appContext.filesDir.toOkioPath(),
            cacheDirectory = appContext.cacheDir.toOkioPath(),
            externalDirectory = appContext.getExternalFilesDir(null)?.toOkioPath(),
        )

    override val databasePath: Path = appContext.getDatabasePath("venera.db").toOkioPath()

    override val versionName: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        runCatching {
            appContext.packageManager
                .getPackageInfo(appContext.packageName, 0)
                .versionName
                .orEmpty()
        }.getOrDefault("")
    }

    override val systemLocale: String = systemJavaLocale.toAppLocaleValue()

    override val batteryLevel: Int?
        get() =
            (appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { value -> value in 0..100 }

    override val incomingLinks = mutableIncomingLinks.asSharedFlow()
    override val volumeKeyEvents = mutableVolumeKeyEvents.asSharedFlow()
    override val appResumedEvents = mutableAppResumedEvents.asSharedFlow()
    override val appObscuredEvents = mutableAppObscuredEvents.asSharedFlow()
    override val appBackgroundedEvents = mutableAppBackgroundedEvents.asSharedFlow()

    init {
        attach(initialActivity)
    }

    override fun applyAppLanguage(language: String) {
        val locale = language.requestedLocale(systemJavaLocale)
        Locale.setDefault(locale)
        LocaleList.setDefault(
            if (language.equals("system", ignoreCase = true) && locale == systemJavaLocale) {
                systemLocaleList
            } else if (locale == systemJavaLocale) {
                LocaleList(locale)
            } else {
                LocaleList(locale, systemJavaLocale)
            },
        )
    }

    override fun createDatabaseDriver(): SqlDriver =
        AndroidSqliteDriver(
            schema = VeneraDatabaseSchema,
            context = appContext.applicationContext,
            name = "venera.db",
        )

    override suspend fun prepareTransientStorage() {
        withContext(Dispatchers.IO) {
            listOf(
                paths.cacheDirectory / PICKED_FILE_DIRECTORY_NAME,
                paths.cacheDirectory / LEGACY_EXPORT_DIRECTORY_NAME,
            ).forEach { directory ->
                runCatching {
                    if (fileSystem.exists(directory)) fileSystem.deleteRecursively(directory)
                }.onFailure { throwable ->
                    AppLogger.warning("AndroidStorage", "Could not clear a transient storage directory", throwable)
                }
            }
        }
    }

    private fun requestHighRefreshRate() {
        runCatching {
            @Suppress("DEPRECATION")
            val display =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    activity.display
                } else {
                    (appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
                } ?: return
            val current = display.mode
            val preferred =
                display.supportedModes
                    .asSequence()
                    .filter { mode ->
                        mode.physicalWidth == current.physicalWidth && mode.physicalHeight == current.physicalHeight
                    }.maxByOrNull { mode -> mode.refreshRate }
                    ?: return
            if (preferred.modeId == current.modeId) return
            activity.window.attributes =
                activity.window.attributes.apply {
                    preferredDisplayModeId = preferred.modeId
                }
        }.onFailure { throwable ->
            AppLogger.warning("Display", "Could not request the highest refresh rate", throwable)
        }
    }

    override suspend fun pickFiles(
        filters: List<FilePickerFilter>,
        allowMultiple: Boolean,
    ): List<PickedFile> {
        val uris =
            suspendCancellableCoroutine { continuation ->
                val mimeTypes = filters.flatMap(FilePickerFilter::mimeTypes).ifEmpty { listOf("*/*") }.toTypedArray()
                val callback: (List<Uri>) -> Unit = { selectedUris ->
                    if (continuation.isActive) continuation.resume(selectedUris)
                }
                if (!pendingOpen.compareAndSet(null, callback)) {
                    continuation.resume(emptyList())
                    return@suspendCancellableCoroutine
                }
                continuation.invokeOnCancellation { pendingOpen.compareAndSet(callback, null) }
                runCatching { checkNotNull(openDocumentsLauncher).launch(mimeTypes) }.onFailure { throwable ->
                    pendingOpen.compareAndSet(callback, null)
                    AppLogger.warning("AndroidStorage", "Could not open the document picker", throwable)
                    if (continuation.isActive) continuation.resume(emptyList())
                }
            }
        val selected = if (allowMultiple) uris else uris.take(1)
        return withContext(Dispatchers.IO) { selected.mapNotNull(::copyUriToCache) }
    }

    override fun releasePickedFile(file: PickedFile) {
        val parent = paths.cacheDirectory / PICKED_FILE_DIRECTORY_NAME
        if (!file.path.isInside(parent)) return
        runCatching {
            if (fileSystem.exists(file.path)) fileSystem.delete(file.path)
        }.onFailure { throwable ->
            AppLogger.warning("AndroidStorage", "Could not release a selected document", throwable)
        }
    }

    override suspend fun pickDirectory(): Path? {
        val uri = selectDirectoryUri() ?: return null
        return withContext(Dispatchers.IO) { copyDocumentTreeToManagedDirectory(uri) }
    }

    override suspend fun pickWritableDirectory(): Path? {
        val uri = selectDirectoryUri() ?: return null
        val path =
            withContext(Dispatchers.IO) {
                runCatching { resolveExternalTreePath(uri) }
                    .onFailure { throwable ->
                        AppLogger.warning("AndroidStorage", "The selected directory is invalid", throwable)
                    }.getOrNull()
            } ?: return null
        if (withContext(Dispatchers.IO) { isWritableDirectory(path) }) return path
        if (!ensureBroadStorageAccess()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                requireWritableDirectory(path)
                path
            }.onFailure { throwable ->
                AppLogger.warning("AndroidStorage", "The selected directory is not writable", throwable)
            }.getOrNull()
        }
    }

    private fun isWritableDirectory(path: Path): Boolean = runCatching { requireWritableDirectory(path) }.isSuccess

    override suspend fun pickImageSaveDirectory(): String? {
        val uri = selectDirectoryUri() ?: return null
        withContext(Dispatchers.IO) {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        return uri.toString()
    }

    override fun imageSaveDirectoryLabel(directory: String): String =
        runCatching { DocumentsContract.getTreeDocumentId(directory.toUri()) }.getOrDefault(directory)

    override suspend fun saveImageToDirectory(
        directory: String,
        suggestedName: String,
        bytes: ByteArray,
        mimeType: String,
    ): String =
        withContext(Dispatchers.IO) {
            val treeUri = directory.toUri()
            val parent =
                DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri),
                )
            val resolver = appContext.contentResolver
            // Document providers create a unique name when a document with this name already exists.
            val document =
                DocumentsContract.createDocument(resolver, parent, mimeType, suggestedName)
                    ?: error("Could not create the image in the selected directory")
            try {
                resolver.openOutputStream(document)?.use { it.write(bytes) }
                    ?: error("Could not open the image for writing")
            } catch (throwable: Throwable) {
                throwable.runCleanup { DocumentsContract.deleteDocument(resolver, document) }
                throw throwable
            }
            val name = runCatching { queryDisplayName(appContext, document) }.getOrNull() ?: suggestedName
            "${imageSaveDirectoryLabel(directory)}/$name"
        }

    private fun requireWritableDirectory(path: Path) {
        require(fileSystem.exists(path) && fileSystem.metadata(path).isDirectory) {
            "The selected storage directory does not exist"
        }
        val probe = path / ".venera-write-test-${System.nanoTime()}"
        try {
            fileSystem.write(probe) { writeUtf8("ok") }
        } finally {
            if (fileSystem.exists(probe)) fileSystem.delete(probe)
        }
    }

    override fun releasePickedDirectory(path: Path) {
        val parent = (paths.externalDirectory ?: paths.dataDirectory) / PICKED_DIRECTORY_NAME
        if (!path.isInside(parent)) return
        runCatching {
            if (fileSystem.exists(path)) fileSystem.deleteRecursively(path)
        }.onFailure { throwable ->
            AppLogger.warning("AndroidStorage", "Could not remove the imported document tree", throwable)
        }
    }

    override suspend fun prepareLocalLibraryDirectory(path: Path) {
        withContext(Dispatchers.IO) {
            runCatching {
                fileSystem.createDirectories(path)
                val marker = path / ".nomedia"
                if (!fileSystem.exists(marker)) fileSystem.write(marker) { }
            }.onFailure { throwable ->
                AppLogger.warning("AndroidStorage", "Could not create the local-library media marker", throwable)
            }
        }
    }

    override suspend fun saveFile(
        suggestedName: String,
        bytes: ByteArray,
        filter: FilePickerFilter?,
    ): String? {
        val uri =
            suspendCancellableCoroutine { continuation ->
                val callback: (Uri?) -> Unit = { uri ->
                    if (continuation.isActive) continuation.resume(uri)
                }
                if (!pendingCreate.compareAndSet(null, callback)) {
                    continuation.resume(null)
                    return@suspendCancellableCoroutine
                }
                continuation.invokeOnCancellation { pendingCreate.compareAndSet(callback, null) }
                val intent =
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(filter?.mimeTypes?.firstOrNull() ?: "application/octet-stream")
                        .putExtra(Intent.EXTRA_TITLE, suggestedName)
                runCatching { checkNotNull(createDocumentLauncher).launch(intent) }.onFailure { throwable ->
                    pendingCreate.compareAndSet(callback, null)
                    AppLogger.warning("AndroidStorage", "Could not open the document creator", throwable)
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        if (uri == null) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                appContext.contentResolver.openOutputStream(uri)?.use { stream -> stream.write(bytes) }
                    ?: error("The selected document could not be opened for writing")
                uri.toString()
            }.onFailure { throwable ->
                throwable.runCleanup { appContext.contentResolver.delete(uri, null, null) }
                AppLogger.warning("Export", "Could not save the selected document", throwable)
            }.getOrNull()
        }
    }

    override suspend fun readClipboardText(): String? {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip
            ?.getItemAt(0)
            ?.coerceToText(appContext)
            ?.toString()
    }

    override suspend fun writeClipboardText(text: String) {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        // The SDK exposes primaryClip as a read-only Kotlin property.
        @Suppress("UsePropertyAccessSyntax")
        clipboard.setPrimaryClip(ClipData.newPlainText("Venera", text))
    }

    override fun openUrl(url: String): Boolean =
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            true
        }.getOrDefault(false)

    override fun shareText(text: String): Boolean =
        runCatching {
            val intent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
            activity.startActivity(Intent.createChooser(intent, null))
            true
        }.getOrDefault(false)

    override fun shareFile(path: Path, mimeType: String?): Boolean =
        runCatching {
            val uri =
                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.files",
                    path.toFile(),
                )
            val intent =
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType ?: "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            activity.startActivity(Intent.createChooser(intent, null))
            true
        }.getOrDefault(false)

    override suspend fun authenticate(reason: String): AuthenticationResult {
        val activity = attachedActivity ?: return AuthenticationResult.Unavailable
        val authenticators =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(activity).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            return AuthenticationResult.Unavailable
        }
        return suspendCancellableCoroutine { continuation ->
            activity.runOnUiThread {
                fun complete(result: AuthenticationResult) {
                    if (continuation.isActive) continuation.resume(result)
                }
                runCatching {
                    val executor = activity.mainExecutor
                    val prompt =
                        BiometricPrompt(
                            activity,
                            executor,
                            object : BiometricPrompt.AuthenticationCallback() {
                                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                    complete(AuthenticationResult.Success)
                                }

                                override fun onAuthenticationError(
                                    errorCode: Int,
                                    errString: CharSequence,
                                ) {
                                    val result =
                                        if (
                                            errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT ||
                                            errorCode == BiometricPrompt.ERROR_HW_UNAVAILABLE ||
                                            errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                                            errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL
                                        ) {
                                            AuthenticationResult.Unavailable
                                        } else {
                                            AuthenticationResult.Failed
                                        }
                                    complete(result)
                                }
                            },
                        )
                    continuation.invokeOnCancellation { prompt.cancelAuthentication() }
                    prompt.authenticate(
                        BiometricPrompt.PromptInfo
                            .Builder()
                            .setTitle("Venera")
                            .setSubtitle(reason)
                            .setAllowedAuthenticators(authenticators)
                            .build(),
                    )
                }.onFailure { throwable ->
                    AppLogger.warning("Auth", "Could not start system authentication", throwable)
                    complete(AuthenticationResult.Unavailable)
                }
            }
        }
    }

    override fun setKeepScreenOn(enabled: Boolean) {
        val activity = attachedActivity ?: return
        activity.runOnUiThread {
            if (enabled) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    override fun setVolumeKeyHandlingEnabled(enabled: Boolean) {
        volumeKeyHandlingEnabled = enabled
    }

    override fun setSystemStatusBarVisible(visible: Boolean) {
        fullScreen = !visible
        val activity = attachedActivity ?: return
        activity.runOnUiThread {
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (visible) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun toggleFullScreen(): Boolean {
        setSystemStatusBarVisible(fullScreen)
        return true
    }

    override fun cycleScreenOrientation(): Boolean {
        val activity = attachedActivity ?: return false
        activity.requestedOrientation =
            nextReaderOrientation(activity.requestedOrientation)
        return true
    }

    override fun resetScreenOrientation() {
        val activity = attachedActivity ?: return
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override suspend fun ensureDownloadNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        if (
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return true
        }
        return suspendCancellableCoroutine { continuation ->
            val callback: (Boolean) -> Unit = {
                // A foreground service remains valid when notification permission is denied;
                // Android still exposes it through the active-apps surface.
                if (continuation.isActive) continuation.resume(true)
            }
            if (!pendingNotificationPermission.compareAndSet(null, callback)) {
                continuation.resume(true)
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { pendingNotificationPermission.compareAndSet(callback, null) }
            runCatching {
                checkNotNull(notificationPermissionLauncher).launch(Manifest.permission.POST_NOTIFICATIONS)
            }.onFailure { throwable ->
                pendingNotificationPermission.compareAndSet(callback, null)
                AppLogger.warning("Notification", "Could not request notification permission", throwable)
                if (continuation.isActive) continuation.resume(true)
            }
        }
    }

    override fun updateDownloadForeground(status: DownloadForegroundStatus?) {
        val intent = Intent(appContext, DownloadForegroundService::class.java)
        if (status == null) {
            appContext.stopService(intent)
            return
        }
        intent
            .putExtra(DownloadForegroundService.EXTRA_TITLE, status.title)
            .putExtra(DownloadForegroundService.EXTRA_COMPLETED, status.completedItems)
            .putExtra(DownloadForegroundService.EXTRA_TOTAL, status.totalItems)
            .putExtra(DownloadForegroundService.EXTRA_QUEUED, status.queuedTasks)
            .putExtra(DownloadForegroundService.EXTRA_SPEED, status.speedBytesPerSecond)
        runCatching { ContextCompat.startForegroundService(appContext, intent) }.onFailure { throwable ->
            AppLogger.warning("Download", "Failed to update the Android foreground service", throwable)
        }
    }

    fun handleVolumeKey(event: KeyEvent): Boolean {
        if (!volumeKeyHandlingEnabled || event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        val value =
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> VolumeKeyEvent.Up
                KeyEvent.KEYCODE_VOLUME_DOWN -> VolumeKeyEvent.Down
                else -> return false
            }
        return mutableVolumeKeyEvents.tryEmit(value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun handleIntent(intent: Intent?) {
        // This flow queues an initial deep link until Compose subscribes. A later launcher
        // opening must not replay a link from an earlier Activity in the process session.
        if (intent?.action == Intent.ACTION_MAIN) mutableIncomingLinks.resetReplayCache()
        val value =
            when (intent?.action) {
                Intent.ACTION_VIEW -> intent.dataString
                Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                else -> null
            }
        if (!value.isNullOrBlank()) mutableIncomingLinks.tryEmit(value)
    }

    override suspend fun beginFollowUpdatesForeground(onStop: (String?) -> Unit) {
        FollowUpdatesForegroundService.begin(appContext, onStop)
    }

    override fun updateFollowUpdatesForeground(status: FollowUpdatesTaskState) {
        FollowUpdatesForegroundService.update(status)
    }

    override suspend fun endFollowUpdatesForeground(status: FollowUpdatesTaskState) {
        FollowUpdatesForegroundService.end(appContext, status)
    }

    override fun followUpdatesNotificationsEnabled(): Boolean {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = manager.getNotificationChannel(FollowUpdatesForegroundService.CHANNEL_ID)
        return manager.areNotificationsEnabled() && channel?.importance != NotificationManager.IMPORTANCE_NONE
    }

    override fun followUpdatesLiveUpdatesEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return true
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = manager.getNotificationChannel(FollowUpdatesForegroundService.CHANNEL_ID)
        return manager.canPostPromotedNotifications() &&
            (channel == null || channel.importance >= NotificationManager.IMPORTANCE_LOW)
    }

    override suspend fun openFollowUpdatesNotificationSettings() =
        withContext(Dispatchers.Main.immediate) {
            val currentActivity = attachedActivity ?: return@withContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = manager.getNotificationChannel(FollowUpdatesForegroundService.CHANNEL_ID)
            val intent =
                when {
                    !manager.areNotificationsEnabled() -> {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                    }

                    channel != null && channel.importance < NotificationManager.IMPORTANCE_LOW -> {
                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, FollowUpdatesForegroundService.CHANNEL_ID)
                    }

                    Build.VERSION.SDK_INT >= 36 && !manager.canPostPromotedNotifications() -> {
                        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                    }

                    else -> {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                    }
                }
            runCatching { currentActivity.startActivity(intent) }.onFailure {
                runCatching {
                    currentActivity.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            "package:${appContext.packageName}".toUri(),
                        ),
                    )
                }.onFailure { error ->
                    AppLogger.warning("Notification", "Could not open notification settings", error)
                }
            }
            Unit
        }

    override fun close() {
        attachedActivity?.let(::detach)
    }

    private fun hasPendingPlatformDialog(): Boolean =
        pendingOpen.get() != null ||
            pendingDirectory.get() != null ||
            pendingCreate.get() != null ||
            pendingNotificationPermission.get() != null ||
            pendingStoragePermission.get() != null

    private suspend fun selectDirectoryUri(): Uri? =
        suspendCancellableCoroutine { continuation ->
            val callback: (Uri?) -> Unit = { uri ->
                if (continuation.isActive) continuation.resume(uri)
            }
            if (!pendingDirectory.compareAndSet(null, callback)) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { pendingDirectory.compareAndSet(callback, null) }
            runCatching { checkNotNull(openDirectoryLauncher).launch(null) }.onFailure { throwable ->
                pendingDirectory.compareAndSet(callback, null)
                AppLogger.warning("AndroidStorage", "Could not open the directory picker", throwable)
                if (continuation.isActive) continuation.resume(null)
            }
        }

    private suspend fun ensureBroadStorageAccess(): Boolean {
        return hasBroadStorageAccess() ||
            suspendCancellableCoroutine { continuation ->
                val callback: (Boolean) -> Unit = { granted ->
                    if (continuation.isActive) continuation.resume(granted)
                }
                if (!pendingStoragePermission.compareAndSet(null, callback)) {
                    continuation.resume(false)
                    return@suspendCancellableCoroutine
                }
                continuation.invokeOnCancellation { pendingStoragePermission.compareAndSet(callback, null) }
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val intent =
                            Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                "package:${appContext.packageName}".toUri(),
                            )
                        runCatching { checkNotNull(allFilesAccessLauncher).launch(intent) }
                            .getOrElse {
                                checkNotNull(allFilesAccessLauncher).launch(
                                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                                )
                            }
                    } else {
                        checkNotNull(legacyStoragePermissionLauncher).launch(
                            arrayOf(
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ),
                        )
                    }
                }.onFailure { throwable ->
                    pendingStoragePermission.compareAndSet(callback, null)
                    AppLogger.warning("AndroidStorage", "Could not request broad storage access", throwable)
                    if (continuation.isActive) continuation.resume(false)
                }
            }
    }

    private fun hasBroadStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    private fun resolveExternalTreePath(uri: Uri): Path {
        require(uri.authority == EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY) {
            "Only Android external-storage directories can be used as the local library"
        }
        val documentId = DocumentsContract.getTreeDocumentId(uri)
        val volume = documentId.substringBefore(':')
        val relative = documentId.substringAfter(':', "")
        require(volume.isNotBlank()) { "The selected storage volume is invalid" }
        val root =
            if (volume.equals("primary", ignoreCase = true)) {
                Environment.getExternalStorageDirectory().toOkioPath()
            } else {
                File("/storage/$volume").toOkioPath()
            }
        val segments = relative.replace('\\', '/').split('/').filter(String::isNotBlank)
        require(segments.none { segment -> segment == "." || segment == ".." }) {
            "The selected storage directory is unsafe"
        }
        return segments.fold(root) { current, segment -> current / segment }
    }

    private fun copyUriToCache(uri: Uri): PickedFile? {
        var target: Path? = null
        return runCatching {
            val name = queryDisplayName(appContext, uri) ?: "import-${System.currentTimeMillis()}"
            val targetDirectory = paths.cacheDirectory / PICKED_FILE_DIRECTORY_NAME
            fileSystem.createDirectories(targetDirectory)
            val destination = uniquePath(targetDirectory, name.sanitizeFileName())
            target = destination
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                fileSystem.write(destination) {
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        write(buffer, 0, read)
                    }
                }
            } ?: error("The selected document could not be opened")
            PickedFile(
                name = name,
                path = destination,
                mimeType = appContext.contentResolver.getType(uri),
            )
        }.onFailure { throwable ->
            target?.let { path -> throwable.runCleanup { fileSystem.delete(path) } }
            AppLogger.warning("AndroidStorage", "Could not copy a selected document", throwable)
        }.getOrNull()
    }

    private fun copyDocumentTreeToManagedDirectory(treeUri: Uri): Path? {
        var destination: Path? = null
        return runCatching {
            val documentId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocument = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
            val rootName = queryDisplayName(appContext, rootDocument)?.sanitizeFileName().orEmpty().ifBlank { "import" }
            val parent = (paths.externalDirectory ?: paths.dataDirectory) / PICKED_DIRECTORY_NAME
            fileSystem.createDirectories(parent)
            val target = uniquePath(parent, rootName)
            destination = target
            fileSystem.createDirectories(target)
            copyDocumentChildren(treeUri, rootDocument, target, 0)
            target
        }.onFailure { throwable ->
            destination?.let { path ->
                throwable.runCleanup { if (fileSystem.exists(path)) fileSystem.deleteRecursively(path) }
            }
            AppLogger.warning("AndroidStorage", "Could not copy the selected document tree", throwable)
        }.getOrNull()
    }

    private fun copyDocumentChildren(
        treeUri: Uri,
        parentDocument: Uri,
        destination: Path,
        depth: Int,
    ) {
        require(depth <= MAX_DOCUMENT_TREE_DEPTH) { "The selected directory is nested too deeply" }
        val childrenUri =
            DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getDocumentId(parentDocument),
            )
        appContext.contentResolver
            .query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val typeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                    val name =
                        cursor
                            .getString(nameColumn)
                            .orEmpty()
                            .sanitizeFileName()
                            .ifBlank { "item" }
                    val target = uniquePath(destination, name)
                    if (cursor.getString(typeColumn) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        fileSystem.createDirectories(target)
                        copyDocumentChildren(treeUri, childUri, target, depth + 1)
                    } else {
                        appContext.contentResolver.openInputStream(childUri)?.use { input ->
                            fileSystem.write(target) {
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    write(buffer, 0, read)
                                }
                            }
                        } ?: error("A document in the selected directory could not be opened: $name")
                    }
                }
            }
    }

    private fun uniquePath(
        directory: Path,
        name: String,
    ): Path {
        var target = directory / name
        var suffix = 2
        while (fileSystem.exists(target)) {
            val extension = name.substringAfterLast('.', "").takeIf(String::isNotBlank)
            val stem = if (extension == null) name else name.removeSuffix(".$extension")
            target = directory / if (extension == null) "$stem ($suffix)" else "$stem ($suffix).$extension"
            suffix += 1
        }
        return target
    }

    private fun String.sanitizeFileName(): String = replace(Regex("""[\\/:*?"<>|]"""), "_")
}

internal fun nextReaderOrientation(current: Int): Int =
    when (current) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

private const val MAX_DOCUMENT_TREE_DEPTH = 64

private fun String.requestedLocale(systemLocale: Locale): Locale =
    when (replace('_', '-').lowercase()) {
        "zh-cn", "zh-hans" -> Locale.forLanguageTag("zh-CN")
        "zh-tw", "zh-hant", "zh-hk", "zh-mo" -> Locale.forLanguageTag("zh-TW")
        "en", "en-us" -> Locale.US
        else -> systemLocale.normalizedResourceLocale()
    }

private fun Locale.normalizedResourceLocale(): Locale =
    when {
        language != "zh" -> {
            this
        }

        script.equals("Hant", ignoreCase = true) || country in setOf("TW", "HK", "MO") -> {
            Locale.forLanguageTag("zh-TW")
        }

        else -> {
            Locale.forLanguageTag("zh-CN")
        }
    }

private fun Locale.toAppLocaleValue(): String =
    listOf(language, country).filter(String::isNotBlank).joinToString("_")

private const val PICKED_DIRECTORY_NAME = "imported_directories"
private const val PICKED_FILE_DIRECTORY_NAME = "picker"
private const val LEGACY_EXPORT_DIRECTORY_NAME = "exports"
private const val EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY = "com.android.externalstorage.documents"

private fun Path.isInside(parent: Path): Boolean {
    if (normalized() == parent.normalized()) return false
    val relative = runCatching { normalized().relativeTo(parent.normalized()) }.getOrNull() ?: return false
    return relative.segments.none { segment -> segment == ".." }
}

private fun queryDisplayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
