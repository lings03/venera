package com.lings.venera.platform

import app.cash.sqldelight.db.SqlDriver
import com.lings.venera.data.FollowUpdatesTaskState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import okio.Path

enum class AppPlatform {
    Android,
    Windows,
    MacOS,
}

data class AppPaths(
    val dataDirectory: Path,
    val cacheDirectory: Path,
    val externalDirectory: Path? = null,
    val legacyDataDirectories: List<Path> = emptyList(),
)

data class FilePickerFilter(
    val description: String,
    val extensions: List<String> = emptyList(),
    val mimeTypes: List<String> = emptyList(),
)

data class PickedFile(
    val name: String,
    val path: Path,
    val mimeType: String? = null,
)

data class DownloadForegroundStatus(
    val title: String,
    val completedItems: Long,
    val totalItems: Long,
    val queuedTasks: Int,
    val speedBytesPerSecond: Long = 0,
)

enum class AuthenticationResult {
    Success,
    Failed,
    Unavailable,
}

enum class VolumeKeyEvent {
    Up,
    Down,
}

sealed interface WebViewRuntimeState {
    data object Idle : WebViewRuntimeState

    data class Preparing(
        val progress: Float? = null,
    ) : WebViewRuntimeState

    data object Ready : WebViewRuntimeState

    data class Failed(
        val message: String,
        val restartRequired: Boolean = false,
    ) : WebViewRuntimeState
}

interface PlatformServices {
    val platform: AppPlatform
    val supportsDynamicColors: Boolean
        get() = false
    val dynamicColorSeed: Int?
        get() = null
    val supportsBlurEffects: Boolean
        get() = true
    val supportsPredictiveBack: Boolean
        get() = false
    val paths: AppPaths
    val databasePath: Path
    val versionName: String
    val systemLocale: String
    val batteryLevel: Int?
        get() = null
    val incomingLinks: Flow<String>
    val volumeKeyEvents: Flow<VolumeKeyEvent>
    val appResumedEvents: Flow<Unit>
        get() = emptyFlow()
    val appObscuredEvents: Flow<Unit>
        get() = emptyFlow()
    val appBackgroundedEvents: Flow<Unit>
        get() = emptyFlow()
    val webViewRuntimeState: Flow<WebViewRuntimeState>
        get() = flowOf(WebViewRuntimeState.Ready)

    fun applyAppLanguage(language: String) = Unit

    fun createDatabaseDriver(): SqlDriver

    suspend fun prepareTransientStorage() = Unit

    suspend fun pickFiles(
        filters: List<FilePickerFilter>,
        allowMultiple: Boolean = false,
    ): List<PickedFile>

    fun releasePickedFile(file: PickedFile) = Unit

    suspend fun pickDirectory(): Path?

    suspend fun pickWritableDirectory(): Path? = pickDirectory()

    /** A local path on desktop, or a persisted document-tree URI on Android. */
    suspend fun pickImageSaveDirectory(): String? = pickWritableDirectory()?.toString()

    fun imageSaveDirectoryLabel(directory: String): String = directory

    /** Saves without a picker, preserving existing files with the same name. Throws on failure. */
    suspend fun saveImageToDirectory(
        directory: String,
        suggestedName: String,
        bytes: ByteArray,
        mimeType: String,
    ): String = saveImageToLocalDirectory(directory, suggestedName, bytes)

    fun releasePickedDirectory(path: Path) = Unit

    suspend fun prepareLocalLibraryDirectory(path: Path) = Unit

    suspend fun saveFile(
        suggestedName: String,
        bytes: ByteArray,
        filter: FilePickerFilter? = null,
    ): String?

    suspend fun readClipboardText(): String?

    suspend fun writeClipboardText(text: String)

    suspend fun writeClipboardImage(path: Path): Boolean = false

    fun openUrl(url: String): Boolean

    fun openPath(path: Path): Boolean = false

    fun shareText(text: String): Boolean

    fun shareFile(path: Path, mimeType: String? = null): Boolean

    suspend fun authenticate(reason: String): AuthenticationResult

    fun setKeepScreenOn(enabled: Boolean)

    fun setVolumeKeyHandlingEnabled(enabled: Boolean)

    fun setSystemStatusBarVisible(visible: Boolean) = Unit

    fun toggleFullScreen(): Boolean = false

    fun cycleScreenOrientation(): Boolean = false

    fun resetScreenOrientation() = Unit

    suspend fun prepareWebViewRuntime() = Unit

    suspend fun ensureDownloadNotificationPermission(): Boolean = true

    fun updateDownloadForeground(status: DownloadForegroundStatus?) = Unit

    suspend fun beginFollowUpdatesForeground(onStop: (String?) -> Unit) = Unit

    fun updateFollowUpdatesForeground(status: FollowUpdatesTaskState) = Unit

    suspend fun endFollowUpdatesForeground(status: FollowUpdatesTaskState) = Unit

    fun followUpdatesNotificationsEnabled(): Boolean = true

    fun followUpdatesLiveUpdatesEnabled(): Boolean = true

    suspend fun openFollowUpdatesNotificationSettings() = Unit

    fun close()
}
