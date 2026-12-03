package com.lings.venera.data

import com.lings.venera.model.FavoriteItem
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** An explicit empty selection is disabled; a null stored selection uses the legacy folder. */
data class FollowUpdateScope(
    val allFolders: Boolean = false,
    val folderNames: Set<String> = emptySet(),
) {
    val isEnabled: Boolean get() = allFolders || folderNames.isNotEmpty()

    fun includes(folderName: String): Boolean = allFolders || folderName in folderNames

    fun select(items: List<FavoriteItem>): List<FavoriteItem> =
        items.filter { includes(it.folderName) }.distinctFollowUpdateItems()
}

fun AppSettings.followUpdateScope(): FollowUpdateScope =
    FollowUpdateScope(
        allFolders = followUpdatesAllFolders,
        folderNames =
            (followUpdatesFolders ?: listOfNotNull(followUpdatesFolder))
                .filter(String::isNotBlank)
                .toSet(),
    )

fun AppSettings.followUpdateIntervalHours(): Int = followUpdatesIntervalHours.takeIf { it in 1..168 } ?: 24

fun AppSettings.withFollowUpdateScope(scope: FollowUpdateScope, intervalHours: Int): AppSettings =
    copy(
        // Keep single-folder selections available through the legacy field as well.
        followUpdatesFolder = scope.folderNames.singleOrNull().takeUnless { scope.allFolders },
        followUpdatesFolders = scope.folderNames.toList(),
        followUpdatesAllFolders = scope.allFolders,
        followUpdatesIntervalHours = intervalHours.takeIf { it in 1..168 } ?: 24,
    )

fun FavoritesRepository.followedItems(settings: AppSettings): Flow<List<FavoriteItem>> {
    val scope = settings.followUpdateScope()
    return allItems.map(scope::select)
}

fun FavoritesRepository.followedItemsNow(settings: AppSettings): List<FavoriteItem> =
    settings.followUpdateScope().select(allItemsNow())

fun FavoritesRepository.followedUpdateCount(settings: AppSettings): Flow<Long> =
    followedItems(settings).map { items ->
        items.count { it.hasNewUpdate && !it.isUnavailableForFollowUpdates }.toLong()
    }

fun FavoritesRepository.followedUpdateCountNow(settings: AppSettings): Long =
    followedItemsNow(settings).count { it.hasNewUpdate && !it.isUnavailableForFollowUpdates }.toLong()

internal val FavoriteItem.followUpdateKey: Pair<String, String> get() = sourceKey to comicId

/** Counts and displays a comic once, while preserving unread state from any selected copy. */
internal fun List<FavoriteItem>.distinctFollowUpdateItems(): List<FavoriteItem> =
    groupBy { it.followUpdateKey }.values.map { copies ->
        val available = copies.filterNot { it.isUnavailableForFollowUpdates }
        val representative = available.maxByOrNull { it.lastCheckTime ?: 0L } ?: copies.first()
        representative.copy(
            hasNewUpdate = available.any { it.hasNewUpdate },
            // An unchecked/older copy still makes this comic due. All copies are synchronized after checking.
            lastCheckTime =
                if (available.isEmpty()) {
                    representative.lastCheckTime
                } else {
                    available.minOf { it.lastCheckTime ?: 0L }.takeUnless { it == 0L }
                },
        )
    }

internal fun FavoriteItem.isDueForFollowUpdates(currentTime: Long, intervalHours: Int): Boolean {
    if (isUnavailableForFollowUpdates) return false
    val lastCheck = lastCheckTime ?: return true
    // A clock correction must not prevent future checks indefinitely.
    if (lastCheck <= 0L || lastCheck > currentTime) return true
    val hours = intervalHours.takeIf { it in 1..168 } ?: 24
    return currentTime - lastCheck >= hours * 60L * 60L * 1_000L
}

internal fun AppSettings.withRenamedFavoriteFolder(oldName: String, newName: String): AppSettings =
    copy(
        quickFavorite = if (quickFavorite == oldName) newName else quickFavorite,
        followUpdatesFolder = if (followUpdatesFolder == oldName) newName else followUpdatesFolder,
        followUpdatesFolders = followUpdatesFolders?.map { if (it == oldName) newName else it }?.distinct(),
    )

internal class FavoriteFolderRenameException(
    val rollbackFailed: Boolean,
    cause: Throwable,
) : IllegalStateException("Could not preserve favorite-folder settings after renaming", cause)

/** Finish or undo both writes even if the page leaves while settings are being saved. */
suspend fun FavoritesRepository.renameFolderWithSettings(
    settingsStore: SettingsStore,
    oldName: String,
    newName: String,
) = withContext(NonCancellable + Dispatchers.Default) {
    if (oldName == newName) return@withContext
    renameFolder(oldName, newName)
    try {
        settingsStore.update { it.withRenamedFavoriteFolder(oldName, newName) }
    } catch (failure: Throwable) {
        val rollback = runCatching { renameFolder(newName, oldName) }
        rollback.exceptionOrNull()?.let(failure::addSuppressed)
        throw FavoriteFolderRenameException(rollback.isFailure, failure)
    }
}
